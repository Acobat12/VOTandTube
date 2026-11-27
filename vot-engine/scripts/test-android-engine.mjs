import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import { readFile } from "node:fs/promises";
import { test } from "node:test";
import vm from "node:vm";
import { createServer } from "node:http";
import {
  VideoTranslationAudioRequest,
  VideoTranslationAudioResponse,
  VideoTranslationRequest,
  VideoTranslationResponse,
  YandexSessionRequest,
  YandexSessionResponse,
} from "@vot.js/shared/protos";
import config from "../src/shims/votSharedConfig.ts";
import { CccHelper, normalizeCccUrl } from "../src/core/customResolvers/ccc.ts";

const script = await readFile(new URL(
  "../../vot-android/src/main/assets/vot/engine.js",
  import.meta.url,
), "utf8");
const input = {
  videoId: "dQw4w9WgXcQ",
  duration: 213,
  title: "Native VOT test",
  requestLang: "en",
  responseLang: "ru",
};

test("API selection is frozen while polling and the next run uses the new setting", async () => {
  const settings = { ...input, useProxy: true };
  const active = createEngine([2, { http: 400 }, 1], {
    translationInput: settings,
    onSleep: () => { settings.useProxy = false; },
  });
  assert.equal((await active.translate()).success, true);
  assert.ok(active.transports.every(({ host }) => host === "vot-worker.kload.workers.dev"));
  const next = createEngine([1], { translationInput: settings });
  assert.equal((await next.translate()).success, true);
  assert.ok(next.transports.every(({ host }) => host === "api.browser.yandex.ru"));
});

test("both API endpoints preserve the complete server audio URL, including signed query", async () => {
  for (const useProxy of [false, true]) {
    for (const audioUrl of [
      "https://vtrans.s3-private.mds.yandex.net/tts/prod/file/audio.mp3?signature=synthetic%2Fvalue&expires=1",
      "https://audio.example/another.mp3?key=synthetic",
    ]) {
      const engine = createEngine([1], { translationInput: { ...input, useProxy }, audioUrl });
      assert.equal((await engine.translate()).url, audioUrl);
    }
  }
});

test("Worker failure never issues a direct API request", async () => {
  const engine = createEngine([], { translationInput: { ...input, useProxy: true }, httpFailure: 503 });
  assert.equal((await engine.translate()).success, false);
  assert.ok(engine.transports.every(({ host }) => host === "vot-worker.kload.workers.dev"));
});

test("a missing native endpoint cannot silently select the library's direct default", async () => {
  let requests = 0;
  const context = vm.createContext({ VotNative: {
    log() {},
    async request() { requests += 1; throw new Error("Unexpected network request"); },
  } });
  vm.runInContext(script, context);
  const result = JSON.parse(await context.VotAndroid.translate(JSON.stringify(input)));
  assert.equal(result.success, false);
  assert.match(result.error, /endpoint was not provided/);
  assert.equal(requests, 0);
});

test("real HTTP mock observes direct protobuf, Worker envelope, retries and unchanged audio URL", async (t) => {
  const calls = [];
  const server = createServer(async (req, res) => {
    try {
      const parts = [];
      for await (const chunk of req) parts.push(chunk);
      const wire = Buffer.concat(parts);
      const worker = req.url.startsWith("/worker/");
      const path = req.url.replace(/^\/(worker|direct)/, "");
      const envelope = worker ? JSON.parse(wire.toString()) : null;
      const headers = worker ? envelope.headers : req.headers;
      const bytes = worker ? Buffer.from(envelope.body) : wire;
      calls.push({ worker, path, method: req.method, headers, bytes });
      if (path === "/session/create") {
        assert.equal(YandexSessionRequest.decode(bytes).module, "video-translation");
        res.end(YandexSessionResponse.encode(YandexSessionResponse.fromPartial({ secretKey: "test-key", expires: 3600 })).finish());
      } else if (path === "/video-translation/translate") {
        assert.equal(VideoTranslationRequest.decode(bytes).url, `https://youtu.be/${input.videoId}`);
        const count = calls.filter((call) => call.worker === worker && call.path === path).length;
        if (count === 2) { res.writeHead(400); res.end(); return; }
        res.end(VideoTranslationResponse.encode(VideoTranslationResponse.fromPartial({
          status: count === 1 ? 2 : 1, remainingTime: 1,
          url: count === 1 ? "" : `${origin}/ready.mp3?signature=synthetic%2Fvalue`,
        })).finish());
      } else if (req.url === "/ready.mp3?signature=synthetic%2Fvalue") {
        res.writeHead(206, { "Content-Type": "audio/mpeg" });
        res.end(Buffer.from("ID3synthetic-mock-audio"));
      } else { res.writeHead(404); res.end(); }
    } catch (error) { res.writeHead(500); res.end(String(error)); }
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  t.after(() => { server.closeAllConnections(); server.close(); });
  const origin = `http://127.0.0.1:${server.address().port}`;
  for (const worker of [false, true]) {
    const apiBaseUrl = `https://${worker ? "vot-worker.kload.workers.dev" : "api.browser.yandex.ru"}`;
    const native = {
      encodeUtf8: (text) => new Int8Array(Buffer.from(text)),
      decodeUtf8: (bytes) => Buffer.from(bytes).toString("utf8"),
      decodeBase64: (text) => new Int8Array(Buffer.from(text, "base64")),
      hmac: (hash, key, bytes) => new Int8Array(createHmac(hash.replace("-", "").toLowerCase(), key).update(bytes).digest()),
      log() {}, progress() {}, async sleep() {},
      async request(url, headersJson, bytes, method) {
        assert.equal(new URL(url).origin, apiBaseUrl);
        const headers = JSON.parse(headersJson);
        const response = await fetch(`${origin}/${worker ? "worker" : "direct"}${new URL(url).pathname}`, {
          method, redirect: "manual", signal: AbortSignal.timeout(5000),
          headers: worker ? { "Content-Type": "application/json; charset=utf-8" } : headers,
          body: worker ? JSON.stringify({ headers, body: [...new Uint8Array(bytes)] }) : Buffer.from(bytes),
        });
        return JSON.stringify({ status: response.status, headers: {}, body: Buffer.from(await response.arrayBuffer()).toString("base64") });
      },
    };
    const context = vm.createContext({ VotNative: native });
    vm.runInContext(script, context);
    const result = JSON.parse(await context.VotAndroid.translate(JSON.stringify({ ...input, apiBaseUrl })));
    assert.equal(result.success, true);
    assert.equal(result.url, `${origin}/ready.mp3?signature=synthetic%2Fvalue`);
    const audio = await fetch(result.url, { signal: AbortSignal.timeout(5000) });
    assert.equal(audio.status, 206);
    assert.ok((await audio.text()).startsWith("ID3"));
    const apiCalls = calls.filter((call) => call.worker === worker && call.path.startsWith("/video-translation"));
    assert.equal(apiCalls.length, 3);
    assert.ok(apiCalls.every((call) => call.method === "POST"));
    assert.ok(apiCalls.every((call) => call.headers[worker ? "Content-Type" : "content-type"] === "application/x-protobuf"));
  }
});

function createEngine(statuses, { rejectUpload = false, missingChunks = false, translationInput = input, expectedUrl = `https://youtu.be/${input.videoId}`, httpFailure, networkFailure, repeatedPollFailure, remainingTime = 1, audioUrl = "https://example.com/translation.mp3", onSleep = () => {} } = {}) {
  const apiBaseUrl = translationInput.useProxy ? "https://vot-worker.kload.workers.dev" : "https://api.browser.yandex.ru";
  const requests = [];
  const transports = [];
  const progress = [];
  const events = [];
  let downloadCount = 0;
  let uploadCount = 0;
  let sessionUuid;
  let now = Date.now();
  const sleeps = [];
  const native = {
    encodeUtf8: (text) => new Int8Array(Buffer.from(text)),
    decodeUtf8: (bytes) => Buffer.from(bytes.buffer, bytes.byteOffset, bytes.byteLength).toString("utf8"),
    decodeBase64: (text) => new Int8Array(Buffer.from(text, "base64")),
    hmac: (hash, key, bytes) => new Int8Array(createHmac(hash.replace("-", "").toLowerCase(), key).update(bytes).digest()),
    log() {},
    progress: (state, seconds, _completed, _total, detail, retryAfterSeconds = 0) => progress.push({ state, seconds, detail, retryAfterSeconds }),
    sleep: async (ms) => { events.push("sleep"); sleeps.push(ms); now += ms; onSleep(); },
    downloadAudio: async () => {
      downloadCount += 1;
      return JSON.stringify({ chunks: 2, fileId: "native-test-file" });
    },
    readAudioChunk: (index) => new Int8Array([index, 25, 70]),
    request: async (url, headersJson, body, method) => {
      const path = new URL(url).pathname;
      events.push(path);
      const headers = JSON.parse(headersJson);
      transports.push({ host: new URL(url).host, method, headers });
      assert.equal(new URL(url).origin, apiBaseUrl);
      // The native adapter wraps these exact bytes/headers; no JSON chunk expansion in JS.
      assert.equal(headers["Content-Type"], "application/x-protobuf");
      assert.equal(headers["Vtrans-Signature"], createHmac("sha256", config.hmac).update(body).digest("hex"));
      let response;
      if (path === "/session/create") {
        const session = YandexSessionRequest.decode(body);
        sessionUuid = session.uuid;
        assert.equal(session.module, "video-translation");
        response = YandexSessionResponse.encode(YandexSessionResponse.fromPartial({ secretKey: "test-key", expires: 3600 })).finish();
      } else {
        assert.equal(headers["Sec-Vtrans-Sk"], "test-key");
        const token = `${sessionUuid}:${path}:${config.componentVersion}`;
        assert.equal(headers["Sec-Vtrans-Token"], `${createHmac("sha256", config.hmac).update(token).digest("hex")}:${token}`);
        if (path === "/video-translation/translate") {
          if (networkFailure) throw new Error(networkFailure);
          if (httpFailure) return JSON.stringify({ status: httpFailure, headers: {}, body: Buffer.from('{"error":"service_unavailable"}').toString("base64") });
          assert.equal(method, "POST");
          const request = VideoTranslationRequest.decode(body);
          requests.push(request);
          assert.equal(request.url, expectedUrl);
          assert.equal(request.language, translationInput.requestLang);
          assert.equal(request.responseLanguage, translationInput.responseLang);
          assert.equal(request.useLivelyVoice, translationInput.useLivelyVoice ?? false);
          assert.equal(headers.Authorization, translationInput.useLivelyVoice ? `OAuth ${translationInput.apiToken}` : undefined);
          if (!translationInput.bypassCache) {
            assert.equal(request.bypassCache, false);
            assert.equal(request.forceSourceLang, translationInput.forceSourceLang ?? false);
            assert.equal(request.duration, translationInput.duration);
          }
          assert.equal(request.videoTitle, translationInput.title);
          const next = statuses.shift() ?? (requests.length > 1 && repeatedPollFailure ? { http: repeatedPollFailure } : 1);
          if (typeof next === "object" && next.http) {
            return JSON.stringify({ status: next.http, headers: next.headers ?? {}, body: Buffer.from('{"error":"poll_rejected"}').toString("base64") });
          }
          if (typeof next === "object" && next.network) throw new Error(next.network);
          const status = typeof next === "object" ? next.status : next;
          response = VideoTranslationResponse.encode(VideoTranslationResponse.fromPartial({
            status,
            translationId: "native-translation",
            remainingTime: typeof next === "object" ? next.remainingTime ?? remainingTime : remainingTime,
            url: status === 1 || status === 5 ? audioUrl : "",
          })).finish();
        } else if (path === "/video-translation/audio") {
          assert.equal(method, "PUT");
          const request = VideoTranslationAudioRequest.decode(body);
          assert.equal(request.translationId, "native-translation");
          assert.equal(request.partialAudioInfo.audioPartsLength, 2);
          assert.equal(request.partialAudioInfo.version, 1);
          assert.equal(request.partialAudioInfo.fileId, "native-test-file");
          uploadCount += 1;
          response = VideoTranslationAudioResponse.encode(VideoTranslationAudioResponse.fromPartial({
            status: rejectUpload ? 0 : uploadCount >= (missingChunks ? 3 : 2) ? 2 : 1,
            remainingChunks: uploadCount >= (missingChunks ? 3 : 2) ? [] : [missingChunks ? "0" : "1"],
          })).finish();
        } else {
          assert.fail(`Unexpected VOT endpoint: ${path}`);
        }
      }
      return JSON.stringify({ status: 200, headers: {}, body: Buffer.from(response).toString("base64") });
    },
  };
  const context = vm.createContext({ VotNative: native, Date: class extends Date { static now() { return now; } } });
  vm.runInContext(script, context);
  return {
    translate: () => context.VotAndroid.translate(JSON.stringify({ ...translationInput, apiBaseUrl })).then(JSON.parse),
    requests,
    transports,
    progress,
    sleeps,
    events,
    get downloadCount() { return downloadCount; },
    get uploadCount() { return uploadCount; },
  };
}

test("bundled client signs session and translation requests without browser globals", async () => {
  const engine = createEngine([1]);
  assert.deepEqual(await engine.translate(), { success: true, url: "https://example.com/translation.mp3" });
  assert.equal(engine.requests[0].firstRequest, true);
  assert.equal(engine.downloadCount, 0);
});

const peerId = "235ee983-50f8-4550-9721-febad9b64203";
const peerUrl = `https://framatube.org/videos/watch/${peerId}`;
const peerInput = { ...input, service: "peertube", videoId: peerId, pageUrl: peerUrl, duration: 2714, title: "FrOSCon test", requestLang: "de" };

const cccUrl = "https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf";
const cccInput = { ...input, service: "ccc", videoId: cccUrl, pageUrl: cccUrl, duration: 1523.948, title: "binfmt_bpf" };

test("CCC fragment/query/trailing slash use the page in every signed translate and waiting retry", async () => {
  for (const suffix of ["#t=10", "?tracking=discard#t=10", "/"]) {
    const pageUrl = cccUrl + suffix;
    assert.equal(normalizeCccUrl(pageUrl), cccUrl);
    const engine = createEngine([2, { http: 400 }, 1], { translationInput: { ...cccInput, pageUrl }, expectedUrl: cccUrl });
    assert.equal((await engine.translate()).success, true);
    assert.ok(engine.requests.length >= 3);
    assert.ok(engine.requests.every((r) => r.url === cccUrl && !r.url.includes("cdn.") && !r.url.endsWith(".mp4")));
    assert.equal(engine.downloadCount, 0);
    assert.equal(engine.uploadCount, 0);
    assert.equal(pageUrl, cccUrl + suffix);
  }
});

test("CCC helper preserves custom host and independent page identity across videos", async () => {
  assert.deepEqual(CccHelper.getVideoData(cccUrl + "#t=10", 1523.948), { host: "custom", url: cccUrl, videoId: cccUrl, duration: 1523.948, title: undefined, isStream: false });
  const next = "https://media.ccc.de/v/another-talk";
  for (const url of [cccUrl, next]) {
    const engine = createEngine([2, 1], { translationInput: { ...cccInput, pageUrl: url, videoId: url }, expectedUrl: url });
    assert.equal((await engine.translate()).success, true);
    assert.ok(engine.requests.every((r) => r.url === url));
  }
});

test("CCC does not capture other services, mirrors or raw files and never invokes YouTube upload", async () => {
  for (const url of ["https://cdn.media.ccc.de/talk.mp4", "https://ffmuc.media.ccc.de/v/talk", "https://media.ccc.de.evil.test/v/talk", "https://media.ccc.de/v/talk.mp4", "https://soundcloud.com/example/track", "https://example.bandcamp.com/track/test", peerUrl, "https://youtube.com/watch?v=dQw4w9WgXcQ"]) {
    assert.equal(normalizeCccUrl(url), null);
    const engine = createEngine([1], { translationInput: { ...cccInput, pageUrl: url, videoId: url } });
    assert.equal((await engine.translate()).success, false);
    assert.equal(engine.transports.length, 0);
  }
  const engine = createEngine([6], { translationInput: cccInput, expectedUrl: cccUrl });
  assert.equal((await engine.translate()).errorCode, "SOURCE_AUDIO_UNSUPPORTED");
  assert.equal(engine.downloadCount, 0);
});

test("CCC keeps selected voices, authorization and opt-in Worker without MP4 substitution", async () => {
  const engine = createEngine([2, 1], { translationInput: { ...cccInput, useProxy: true, useLivelyVoice: true, apiToken: "fake-ccc-user-token" }, expectedUrl: cccUrl });
  assert.equal((await engine.translate()).success, true);
  assert.ok(engine.requests.every((r) => r.url === cccUrl && r.useLivelyVoice));
});

test("PeerTube watch and short URLs use the original VOT canonical page in signed requests", async () => {
  for (const pageUrl of [peerUrl, `https://framatube.org/w/${peerId}?tracking=discard#t=10`]) {
    const engine = createEngine([2, 5, 1], { translationInput: { ...peerInput, pageUrl }, expectedUrl: peerUrl });
    assert.equal((await engine.translate()).success, true);
    assert.deepEqual(engine.requests.map((r) => r.url), [peerUrl, peerUrl, peerUrl]);
    assert.equal(engine.downloadCount, 0);
    assert.equal(engine.uploadCount, 0);
  }
});

test("PeerTube preserves lively authorization, selected languages and optional Worker route", async () => {
  const engine = createEngine([2, 1], { translationInput: { ...peerInput, useLivelyVoice: true, apiToken: "fake-peer-user-token", useProxy: true }, expectedUrl: peerUrl });
  assert.equal((await engine.translate()).success, true);
  assert.ok(engine.requests.every((r) => r.useLivelyVoice && r.language === "de" && r.responseLanguage === "ru"));
  assert.equal(engine.downloadCount, 0);
});

test("PeerTube source upload cannot accidentally invoke the YouTube downloader", async () => {
  const engine = createEngine([6], { translationInput: peerInput, expectedUrl: peerUrl });
  const result = await engine.translate();
  assert.equal(result.success, false);
  assert.equal(result.errorCode, "SOURCE_AUDIO_UNSUPPORTED");
  assert.equal(engine.requests.length, 1);
  assert.equal(engine.downloadCount, 0);
  assert.equal(engine.uploadCount, 0);
});

test("invalid PeerTube identity or unsupported service fails before any network request", async () => {
  for (const changes of [
    { service: "other" }, { videoId: "wrong-id" }, { pageUrl: `http://framatube.org/w/${peerId}` },
    { pageUrl: `https://user:secret@framatube.org/w/${peerId}` }, { pageUrl: `https://127.0.0.1/w/${peerId}` },
    { pageUrl: `https://video.local/w/${peerId}` }, { pageUrl: `https://framatube.org:8443/w/${peerId}` },
    { duration: 0 }, { pageUrl: `https://framatube.org/w/p/${peerId}` },
  ]) {
    const engine = createEngine([], { translationInput: { ...peerInput, ...changes }, expectedUrl: peerUrl });
    assert.equal((await engine.translate()).success, false);
    assert.equal(engine.transports.length, 0);
  }
});

test("polling preserves request fields and waits for the complete translation", async () => {
  const engine = createEngine([2, 5, 1]);
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.requests.map((request) => request.firstRequest), [true, true, true]);
  assert.equal(engine.downloadCount, 0);
});

test("AUDIO_REQUESTED uploads native chunks once and waits for confirmation", async () => {
  const engine = createEngine([6, 6, 1]);
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.downloadCount, 1);
  assert.equal(engine.uploadCount, 2);
  assert.ok(engine.progress.some((update) => update.state === "uploading"));
});

test("missing chunks are replayed within a bounded recovery", async () => {
  const engine = createEngine([6, 1], { missingChunks: true });
  const result = await engine.translate();
  assert.equal(result.success, true, result.error);
  assert.equal(engine.uploadCount, 3);
});

test("an unconfirmed audio upload cannot be treated as a translation success", async () => {
  const engine = createEngine([6], { rejectUpload: true });
  const result = await engine.translate();
  assert.equal(result.success, false);
  assert.match(result.error, /rejected/);
});

test("authentication requests return a visible error", async () => {
  const engine = createEngine([7]);
  const result = await engine.translate();
  assert.equal(result.success, false);
  assert.match(result.error, /auth required/);
});

test("chosen languages and retranslation options are preserved in the protobuf request", async () => {
  const engine = createEngine([2, 1], { translationInput: {
    ...input, requestLang: "de", responseLang: "en", bypassCache: true, forceSourceLang: true,
  } });
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.requests.length, 2);
  assert.deepEqual(engine.requests.map((r) => r.bypassCache), [true, false]);
  assert.deepEqual(engine.requests.map((r) => r.forceSourceLang), [true, true]);
  assert.deepEqual(engine.requests.map((r) => r.duration), [213, 213]);
});

test("ready cached audio triggers exactly one original VOT legacy kick, not playback", async () => {
  const engine = createEngine([1, 2, 1], { translationInput: { ...input, bypassCache: true, forceSourceLang: true } });
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.requests.map((r) => r.bypassCache), [true, false, false]);
  assert.deepEqual(engine.requests.map((r) => r.duration), [213, 513, 213]);
  assert.deepEqual(engine.requests.map((r) => r.wasStream), [false, true, false]);
  assert.deepEqual(engine.requests.map((r) => r.forceSourceLang), [true, false, true]);
  assert.equal(engine.downloadCount, 0);
  assert.equal(engine.progress.filter((p) => p.state === "reprocessing").length, 2);
});

test("a service returning ready audio twice cannot masquerade as a new translation", async () => {
  const engine = createEngine([1, 1], { translationInput: { ...input, bypassCache: true } });
  const result = await engine.translate();
  assert.equal(result.success, false);
  assert.equal(result.errorCode, "REPROCESS_NOT_ACCEPTED");
  assert.equal(engine.requests.length, 2);
  assert.equal(engine.sleeps.length, 0);
  assert.equal(engine.downloadCount, 0);
  assert.equal(result.url, undefined);
});

test("legacy kick is retained across chunks then normal polling resumes after WAITING", async () => {
  const engine = createEngine([1, 6, { http: 400 }, 2, 1], { translationInput: { ...input, bypassCache: true, useProxy: true } });
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.requests.map((r) => r.duration), [213, 513, 513, 513, 213]);
  assert.deepEqual(engine.requests.map((r) => r.bypassCache), [true, false, false, false, false]);
  assert.equal(engine.downloadCount, 1);
  assert.equal(engine.uploadCount, 2);
  assert.ok(engine.transports.every((r) => r.host === "vot-worker.kload.workers.dev"));
});

test("a full confirmed upload can complete reprocessing without an intermediate WAITING", async () => {
  const engine = createEngine([6, 1], { translationInput: { ...input, bypassCache: true } });
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.uploadCount, 2);
  assert.deepEqual(engine.requests.map((r) => r.bypassCache), [true, false]);
});

test("confirmed reprocessing chunks clear bypass before HTTP recovery and repeated AUDIO_REQUESTED", async () => {
  const engine = createEngine([6, { http: 400 }, 6, 2, 1], { translationInput: { ...input, bypassCache: true } });
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.requests.map((r) => r.bypassCache), [true, false, false, false, false]);
  assert.equal(engine.downloadCount, 1);
  assert.equal(engine.uploadCount, 2);
});

test("LONG_WAITING also clears one-shot reprocessing flags", async () => {
  const engine = createEngine([1, 3, 1], { translationInput: { ...input, bypassCache: true } });
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.requests.map((r) => r.duration), [213, 513, 213]);
  assert.deepEqual(engine.requests.map((r) => r.bypassCache), [true, false, false]);
});

test("legacy kick failure is not presented as an already accepted running job", async () => {
  const engine = createEngine([1, { http: 400 }], { translationInput: { ...input, bypassCache: true } });
  assert.match((await engine.translate()).error, /HTTP 400/);
  assert.equal(engine.requests.length, 2);
  assert.equal(engine.sleeps.length, 0);
});

test("explicit restore can retry a cached FAILED response using the original legacy kick", async () => {
  const engine = createEngine([0, 6, 2, 1], { translationInput: { ...input, bypassCache: true } });
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.requests.map((r) => r.duration), [213, 513, 513, 213]);
  assert.deepEqual(engine.requests.map((r) => r.bypassCache), [true, false, false, false]);
  assert.equal(engine.uploadCount, 2);
});

test("two explicit FAILED results remain terminal and ordinary failures never auto-restore", async () => {
  const restore = createEngine([0, 0], { translationInput: { ...input, bypassCache: true } });
  assert.match((await restore.translate()).error, /couldn't translate/);
  assert.equal(restore.requests.length, 2);
  const ordinary = createEngine([0]);
  assert.match((await ordinary.translate()).error, /couldn't translate/);
  assert.equal(ordinary.requests.length, 1);
});

test("explicit restore must not retry authorization or rate-limit failures as legacy kicks", async () => {
  for (const failure of [7, { http: 401 }, { http: 403 }, { http: 429 }]) {
    const engine = createEngine([failure], { translationInput: { ...input, bypassCache: true } });
    assert.equal((await engine.translate()).success, false);
    assert.equal(engine.requests.length, 1);
    assert.equal(engine.downloadCount, 0);
  }
});

test("reprocessing preserves lively authorization and chosen languages through fallback", async () => {
  const engine = createEngine([1, 2, 1], { translationInput: {
    ...input, requestLang: "de", bypassCache: true, useLivelyVoice: true, apiToken: "fake-test-token", useProxy: true,
  } });
  assert.equal((await engine.translate()).success, true);
  assert.ok(engine.requests.every((r) => r.language === "de" && r.responseLanguage === "ru" && r.useLivelyVoice));
  assert.equal(engine.transports.filter((r) => r.headers.Authorization === "OAuth fake-test-token").length, 3);
});

test("lively mode sends the existing client's OAuth header", async () => {
  const engine = createEngine([1], { translationInput: { ...input, useLivelyVoice: true, apiToken: "fake-test-token" } });
  assert.equal((await engine.translate()).success, true);
});

test("opt-in Worker routing preserves protobuf signatures and polling", async () => {
  const engine = createEngine([2, 1], { translationInput: { ...input, useProxy: true } });
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.requests.length, 2);
  assert.ok(engine.transports.every((request) => request.host === "vot-worker.kload.workers.dev"));
});

test("Worker uploads retain PUT and original native chunk protocol", async () => {
  const engine = createEngine([6, 1], { translationInput: { ...input, useProxy: true } });
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.downloadCount, 1);
  assert.equal(engine.uploadCount, 2);
  assert.equal(engine.transports.filter((request) => request.method === "PUT").length, 2);
});

test("Worker lively requests preserve the token at the native envelope boundary", async () => {
  const engine = createEngine([1], { translationInput: { ...input, useProxy: true, useLivelyVoice: true, apiToken: "fake-test-token" } });
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.transports.filter((request) => request.headers.Authorization === "OAuth fake-test-token").length, 1);
});

test("Worker errors retain bounded poll recovery and HTTP diagnostics", async () => {
  const engine = createEngine([2, { http: 400 }, 1], { translationInput: { ...input, useProxy: true } });
  assert.equal((await engine.translate()).success, true);
  assert.ok(engine.progress.some((update) => update.state === "retrying" && update.detail.includes("HTTP 400")));
});

test("lively mode cannot silently start without authorization", async () => {
  const engine = createEngine([1], { translationInput: { ...input, useLivelyVoice: true } });
  assert.equal((await engine.translate()).success, false);
  assert.equal(engine.requests.length, 0);
});

test("unsupported target languages fail before any service request", async () => {
  const engine = createEngine([1], { translationInput: { ...input, responseLang: "de" } });
  assert.equal((await engine.translate()).success, false);
  assert.equal(engine.requests.length, 0);
});

test("failed service requests retain the HTTP status and service error", async () => {
  const result = await createEngine([1], { httpFailure: 503 }).translate();
  assert.equal(result.success, false);
  assert.match(result.error, /HTTP 503; service_unavailable/);
});

test("network failures retain the cause without leaking authorization or URLs", async () => {
  const result = await createEngine([1], { networkFailure: "timeout OAuth fake-token https://example.com/?token=secret" }).translate();
  assert.equal(result.success, false);
  assert.match(result.error, /timeout/);
  assert.doesNotMatch(result.error, /fake-token|example.com|secret/);
});

test("HTTP 400 repeats full translate with the fork's firstRequest default and updates the estimate", async () => {
  const engine = createEngine([2, { http: 400 }, { http: 400 }, { status: 2, remainingTime: 460 }, 1], { remainingTime: 700 });
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.requests.map((request) => request.firstRequest), [true, true, true, true, true]);
  const retries = engine.progress.filter((update) => update.state === "retrying");
  assert.equal(retries.length, 2);
  assert.equal(retries[0].seconds, 700);
  assert.match(retries[0].detail, /HTTP 400/);
  assert.deepEqual(engine.progress.filter((update) => update.state === "waiting").map((update) => update.seconds), [700, 460]);
  assert.deepEqual(retries.map((update) => update.retryAfterSeconds), [5, 10]);
  assert.deepEqual(engine.sleeps, [30000, 5000, 10000, 30000]);
});

test("HTTP 400 on the initial request is not hidden as a running translation", async () => {
  const engine = createEngine([{ http: 400 }]);
  assert.match((await engine.translate()).error, /HTTP 400/);
  assert.equal(engine.sleeps.length, 0);
});

test("authorization failure during polling remains a terminal error", async () => {
  const engine = createEngine([2, { http: 401 }]);
  assert.match((await engine.translate()).error, /HTTP 401/);
  assert.equal(engine.requests.length, 2);
  assert.ok(!engine.progress.some((update) => update.state === "retrying"));
});

test("accepted jobs recover from server and transport failures", async () => {
  const engine = createEngine([2, { http: 503 }, { network: "SocketTimeoutException: timeout" }, 1]);
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.progress.filter((update) => update.state === "retrying").length, 2);
});

test("persistent polling errors cannot exceed the overall 30-minute deadline", async () => {
  const engine = createEngine([2], { repeatedPollFailure: 400 });
  assert.match((await engine.translate()).error, /timed out after 30 minutes/);
  assert.ok(engine.requests.length > 2 && engine.requests.length <= 65);
  assert.equal(engine.sleeps.reduce((sum, ms) => sum + ms, 0), 30 * 60 * 1000);
});

test("confirmed chunks are followed immediately by translate, not a stale AUDIO_REQUESTED estimate", async () => {
  const engine = createEngine([{ status: 6, remainingTime: 700 }, { status: 2, remainingTime: 460 }, 1]);
  assert.equal((await engine.translate()).success, true);
  const finalAudio = engine.events.lastIndexOf("/video-translation/audio");
  assert.equal(engine.events[finalAudio + 1], "/video-translation/translate");
  assert.deepEqual(engine.progress.filter((update) => update.state === "waiting").map((update) => update.seconds), [460]);
  assert.equal(engine.progress.find((update) => update.state === "checking").seconds, -1);
  assert.equal(engine.uploadCount, 2);
});

test("post-upload HTTP 400 repeats translate without reuploading confirmed chunks", async () => {
  const engine = createEngine([6, { http: 400 }, { status: 2, remainingTime: 460 }, 6, 1]);
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.downloadCount, 1);
  assert.equal(engine.uploadCount, 2);
  assert.equal(engine.sleeps[0], 5000);
  assert.equal(engine.progress.find((update) => update.state === "retrying").seconds, -1);
  assert.deepEqual(engine.requests.map((request) => request.firstRequest), [true, true, true, true, true]);
});

test("recovered translate resets retry backoff before another temporary failure", async () => {
  const engine = createEngine([2, { http: 400 }, { http: 400 }, 2, { http: 400 }, 1]);
  assert.equal((await engine.translate()).success, true);
  assert.deepEqual(engine.progress.filter((update) => update.state === "retrying").map((update) => update.retryAfterSeconds), [5, 10, 5]);
});

test("rate limiting and Retry-After are respected instead of hammering translate", async () => {
  const engine = createEngine([2, { http: 429, headers: { "Retry-After": "45" } }, 1]);
  assert.equal((await engine.translate()).success, true);
  assert.equal(engine.progress.find((update) => update.state === "retrying").retryAfterSeconds, 45);
  assert.deepEqual(engine.sleeps, [5000, 45000]);
});
