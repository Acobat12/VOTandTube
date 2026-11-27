// Manual anonymous probe. Never reads account storage or uploads audio; at most two translate calls.
import { createHmac } from "node:crypto";
import { readFile } from "node:fs/promises";
import vm from "node:vm";
import { VideoTranslationRequest, VideoTranslationResponse } from "@vot.js/shared/protos";

if (!process.argv.includes("--live")) {
  throw new Error("Explicit --live required: sends one public video URL to the selected service");
}
const useProxy = process.argv.includes("--proxy");
const reprocess = process.argv.includes("--reprocess");
const maxTranslateCalls = reprocess ? 2 : 1;
const host = useProxy ? "vot-worker.kload.workers.dev" : "api.browser.yandex.ru";
const events = [];
let translateCalls = 0;
const native = {
  encodeUtf8: (text) => new Int8Array(Buffer.from(text)),
  decodeUtf8: (bytes) => Buffer.from(bytes.buffer, bytes.byteOffset, bytes.byteLength).toString("utf8"),
  decodeBase64: (text) => new Int8Array(Buffer.from(text, "base64")),
  hmac: (hash, key, bytes) => new Int8Array(createHmac(hash.replace("-", "").toLowerCase(), key).update(bytes).digest()),
  log() {}, progress() {},
  sleep() { throw new Error("Probe does not poll"); },
  downloadAudio() { throw new Error("Probe never downloads or uploads audio"); },
  readAudioChunk() { throw new Error("Probe never uploads audio"); },
  async request(url, headersJson, body, method) {
    const target = new URL(url);
    if (target.host !== host || !["/session/create", "/video-translation/translate"].includes(target.pathname) || translateCalls >= maxTranslateCalls) {
      throw new Error("Probe request limit");
    }
    const headers = JSON.parse(headersJson);
    if (headers.Authorization) throw new Error("Anonymous probe must not send authorization");
    const response = await fetch(url, {
      method,
      headers: useProxy ? { "Content-Type": "application/json" } : headers,
      body: useProxy ? JSON.stringify({ headers, body: Array.from(new Uint8Array(body.buffer, body.byteOffset, body.byteLength)) }) : body,
      redirect: "error", signal: AbortSignal.timeout(45000),
    });
    const bytes = new Uint8Array(await response.arrayBuffer());
    const event = { host, endpoint: target.pathname, http: response.status };
    if (target.pathname.endsWith("/translate")) {
      translateCalls += 1;
      const request = VideoTranslationRequest.decode(body);
      event.request = { bypassCache: request.bypassCache, duration: request.duration, wasStream: request.wasStream };
      if (response.status === 200) {
        try { event.translationStatus = VideoTranslationResponse.decode(bytes).status; } catch { event.invalidProtobuf = true; }
      }
    }
    events.push(event);
    if (translateCalls >= maxTranslateCalls || response.status !== 200) throw new Error("Probe completed");
    return JSON.stringify({ status: response.status, headers: {}, body: Buffer.from(bytes).toString("base64") });
  },
};
const context = vm.createContext({ VotNative: native });
const script = await readFile(new URL("../../vot-android/src/main/assets/vot/engine.js", import.meta.url), "utf8");
vm.runInContext(script, context);
await context.VotAndroid.translate(JSON.stringify({
  videoId: "jNQXAC9IVRw", duration: 19, title: "Me at the zoo", requestLang: "en", responseLang: "ru",
  apiBaseUrl: `https://${host}`, bypassCache: reprocess || process.argv.includes("--bypass"),
}));
console.log(JSON.stringify({ anonymous: true, events, translateCalls }));
if (translateCalls === 0 || events.some((e) => e.http !== 200 || e.invalidProtobuf)) process.exitCode = 1;
