// Opt-in anonymous site probe. No credentials or long-running polling.
import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import { readFile } from "node:fs/promises";
import vm from "node:vm";
import { VideoTranslationRequest, VideoTranslationResponse } from "@vot.js/shared/protos";
import { normalizeCccUrl } from "../src/core/customResolvers/ccc.ts";

assert.ok(process.argv.includes("--live"), "Explicit --live is required");
const page = new URL(process.argv.find((arg) => arg.startsWith("https://")) ?? "https://framatube.org/w/235ee983-50f8-4550-9721-febad9b64203");
const cccUrl = normalizeCccUrl(page.href);
assert.ok((page.origin === "https://framatube.org" || cccUrl) && !page.username && !page.password);
const id = cccUrl ?? /\/(?:w\/|videos\/watch\/)([0-9a-f-]{36})\/?$/.exec(page.pathname)?.[1];
assert.ok(id, "A public FramaTube UUID or CCC talk page is required");
const metadataUrl = cccUrl ? `https://api.media.ccc.de/public/events/${page.pathname.split("/")[2]}` : `https://framatube.org/api/v1/videos/${id}`;
const metadata = await fetch(metadataUrl, { signal: AbortSignal.timeout(30000) });
assert.ok(metadata.ok);
const data = await metadata.json();
const duration = cccUrl ? data.length : data.duration;
assert.ok(duration > 0 && !data.isLive && (cccUrl ? data.frontend_link === cccUrl : data.uuid === id));
const useProxy = process.argv.includes("--proxy");
let calls = 0;
let queued = false;
const native = {
  encodeUtf8: (text) => new Int8Array(Buffer.from(text)),
  decodeUtf8: (bytes) => Buffer.from(bytes.buffer, bytes.byteOffset, bytes.byteLength).toString("utf8"),
  decodeBase64: (text) => new Int8Array(Buffer.from(text, "base64")),
  hmac: (hash, key, body) => new Int8Array(createHmac(hash.replace("-", "").toLowerCase(), key).update(body).digest()),
  log() {},
  progress(stage, seconds) { if (stage === "waiting") { queued = true; console.log(JSON.stringify({ stage, remainingSeconds: seconds })); } },
  async sleep() { throw new Error("Probe stopped before polling"); },
  async downloadAudio() { throw new Error("Probe must not download source audio"); },
  async request(url, headers, body, method) {
    assert.ok(++calls <= 4, "Bounded network requests");
    const target = new URL(url);
    assert.equal(target.hostname, useProxy ? "vot-worker.kload.workers.dev" : "api.browser.yandex.ru");
    assert.ok(["/session/create", "/video-translation/translate"].includes(target.pathname));
    if (target.pathname.endsWith("/translate")) {
      const request = VideoTranslationRequest.decode(body);
      const expectedPage = cccUrl ?? `https://framatube.org/videos/watch/${id}`;
      assert.equal(request.url, expectedPage, "The signed request must contain the canonical page, not a media file");
      console.log(JSON.stringify({ translationUrl: request.url }));
    }
    const response = await fetch(url, {
      method,
      headers: useProxy ? { "Content-Type": "application/json; charset=utf-8" } : JSON.parse(headers),
      body: useProxy ? JSON.stringify({ headers: JSON.parse(headers), body: [...Buffer.from(body)] }) : Buffer.from(body),
      signal: AbortSignal.timeout(60000),
    });
    const bytes = Buffer.from(await response.arrayBuffer());
    const summary = { host: target.hostname, endpoint: target.pathname, http: response.status };
    if (response.ok && target.pathname.endsWith("/translate")) {
      try {
        const decoded = VideoTranslationResponse.decode(bytes);
        Object.assign(summary, { serviceStatus: decoded.status, remainingSeconds: decoded.remainingTime });
      } catch { summary.protobufDecoded = false; }
    }
    console.log(JSON.stringify(summary));
    return JSON.stringify({ status: response.status, headers: Object.fromEntries(response.headers), body: bytes.toString("base64") });
  },
};
const context = vm.createContext({ VotNative: native });
vm.runInContext(await readFile(new URL("../../vot-android/src/main/assets/vot/engine.js", import.meta.url), "utf8"), context);
const result = JSON.parse(await context.VotAndroid.translate(JSON.stringify({
  service: cccUrl ? "ccc" : "peertube", videoId: id, pageUrl: page.href, duration,
  title: cccUrl ? data.title : data.name, requestLang: cccUrl ? "en" : data.language?.id ?? "auto", responseLang: "ru",
  apiBaseUrl: `https://${useProxy ? "vot-worker.kload.workers.dev" : "api.browser.yandex.ru"}`,
})));
console.log(JSON.stringify({ queued, ready: result.success === true, translated: result.success === true, errorCode: result.errorCode ?? null, calls }));
if (result.success && process.argv.includes("--check-audio")) {
  const audio = new URL(result.url);
  const prefix = "https://vtrans.s3-private.mds.yandex.net/tts/prod/";
  assert.ok(audio.href.startsWith(prefix), "Only the known Yandex translation audio prefix may be checked");
  const response = await fetch(audio, { headers: { Range: "bytes=0-4095" }, signal: AbortSignal.timeout(30000) });
  const reader = response.body?.getReader();
  let prefixBytes = Buffer.alloc(0);
  try {
    while (reader && prefixBytes.length < 4096) {
      const chunk = await reader.read();
      if (chunk.done) break;
      prefixBytes = Buffer.concat([prefixBytes, Buffer.from(chunk.value).subarray(0, 4096 - prefixBytes.length)]);
    }
  } finally { await reader?.cancel(); }
  const mp3Header = prefixBytes.subarray(0, 3).toString("ascii") === "ID3" || (prefixBytes[0] === 0xff && (prefixBytes[1] & 0xe0) === 0xe0);
  const storageError = response.ok ? null : /<Code>([A-Za-z0-9_-]+)<\/Code>/.exec(prefixBytes.toString("utf8"))?.[1] ?? "unknown";
  console.log(JSON.stringify({ audioHttp: response.status, contentType: response.headers.get("content-type"), inspectedBytes: prefixBytes.length, mp3Header, storageError }));
  assert.ok(response.ok && mp3Header, "Translated MP3 bytes were not confirmed");
}
