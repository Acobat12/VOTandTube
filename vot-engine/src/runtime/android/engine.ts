import { androidFetch, native } from "./platform";
import VOTClient from "../../client";
import { VideoTranslationStatus } from "@vot.js/core/types/yandex";
import { VideoService } from "@vot.js/core/types/service";
import type { RequestLang, ResponseLang } from "@vot.js/shared/types/data";
import { toErrorMessage } from "../../utils/errors";
import { availableLangs, availableTTS } from "@vot.js/shared/consts";
import { CccHelper } from "../../core/customResolvers/ccc";

type TranslationInput = {
  videoId: string;
  service?: "youtube" | "peertube" | "ccc";
  pageUrl?: string;
  debug?: boolean;
  duration: number;
  title: string;
  requestLang: RequestLang;
  responseLang: ResponseLang;
  apiToken?: string;
  useLivelyVoice?: boolean;
  bypassCache?: boolean;
  forceSourceLang?: boolean;
  apiBaseUrl: string;
};

const MAX_WAIT_MS = 30 * 60 * 1000;
const RETRY_POLL_MS = 5000;
const MAX_RETRY_POLL_MS = 30000;

class ReprocessNotAccepted extends Error {
  constructor() {
    super("The service returned ready audio without confirming a new translation job");
  }
}

class SourceAudioUnsupported extends Error {
  constructor() {
    super("Source audio upload for this service is not supported on Android yet");
  }
}

function videoReference(input: TranslationInput) {
  const service = input.service ?? "youtube";
  if (service === "youtube" && /^[A-Za-z0-9_-]{11}$/.test(input.videoId)) {
    return { host: VideoService.youtube, url: `https://youtu.be/${input.videoId}`, videoId: input.videoId };
  }
  if (service === "ccc") {
    const ccc = CccHelper.getVideoData(input.pageUrl ?? "");
    if (ccc && ccc.videoId === input.videoId) {
      return { host: VideoService.custom, url: ccc.url, videoId: ccc.videoId };
    }
  }
  if (service === "peertube") {
    const match = /^https:\/\/([a-z0-9](?:[a-z0-9.-]*[a-z0-9])?)(?::443)?\/(?:w\/|videos\/(?:watch\/|embed\/)?)([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}|[1-9A-HJ-NP-Za-km-z]{22})\/?(?:[?#].*)?$/i.exec(input.pageUrl ?? "");
    const host = match?.[1].toLowerCase();
    const id = match?.[2];
    if (host?.includes(".") && !host.endsWith(".local") && !/^[0-9.]+$/.test(host) && id &&
      (id.includes("-") || /^[1-9A-HJ-NP-Za-km-z]{22}$/.test(id))) {
      const normalizedId = id.includes("-") ? id.toLowerCase() : id;
      if (normalizedId === input.videoId) {
        const videoId = `/videos/watch/${normalizedId}`;
        return { host: VideoService.peertube, url: `https://${host}${videoId}`, videoId };
      }
    }
  }
  throw new Error("A supported YouTube, HTTPS PeerTube or media.ccc.de page is required");
}

type RequestErrorData = { status?: number; errorMessage?: string; responseJson?: { error?: unknown }; headers?: Record<string, string> };

function requestErrorData(error: unknown): RequestErrorData | undefined {
  return (error as { data?: RequestErrorData })?.data;
}

function safeErrorDetail(error: unknown): string {
  const data = requestErrorData(error);
  return [toErrorMessage(error), data?.status ? `HTTP ${data.status}` : undefined,
    data?.errorMessage, typeof data?.responseJson?.error === "string" ? data.responseJson.error : undefined]
    .filter(Boolean).join("; ")
    .replace(/OAuth\s+\S+/gi, "OAuth [redacted]")
    .replace(/https?:\/\/\S+/g, "[URL]").slice(0, 300);
}

function isRetryablePollError(error: unknown): boolean {
  const data = requestErrorData(error);
  if (data?.status !== undefined) {
    return [400, 408, 429].includes(data.status) || (data.status >= 500 && data.status < 600);
  }
  return typeof data?.errorMessage === "string" && /timeout|timed out|network|connect|host|socket|IOException/i.test(data.errorMessage);
}

function pollRetryDelay(error: unknown, failures: number): number {
  const data = requestErrorData(error);
  const backoff = Math.min(MAX_RETRY_POLL_MS, RETRY_POLL_MS * 2 ** Math.min(failures, 3));
  const value = Object.entries(data?.headers ?? {}).find(([name]) => name.toLowerCase() === "retry-after")?.[1];
  const serverDelay = value ? (/^\d+$/.test(value) ? Number(value) * 1000 : Date.parse(value) - Date.now()) : 0;
  return Math.max(backoff, data?.status === 429 ? MAX_RETRY_POLL_MS : 0,
    Number.isFinite(serverDelay) && serverDelay > 0 ? serverDelay : 0);
}

async function uploadAudio(client: VOTClient, url: string, translationId: string) {
  native.progress("connecting", -1);
  const source = JSON.parse(await native.downloadAudio());
  native.progress("uploading", -1, 0, source.chunks);
  for (let replay = 0; replay < 2; replay += 1) {
    for (let index = 0; index < source.chunks; index += 1) {
      const bytes = native.readAudioChunk(index);
      native.progress("uploading", -1, index, source.chunks);
      let response;
      for (let attempt = 0; attempt < 3; attempt += 1) {
        try {
          response = await client.requestVtransAudio(
            url,
            translationId,
            { audioFile: new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength), chunkId: index },
            { audioPartsLength: source.chunks, fileId: source.fileId, version: 1 },
          );
          break;
        } catch (error) {
          if (attempt === 2) throw error;
          await native.sleep(2000 * (attempt + 1));
        }
      }
      if (response?.status === 2 && response.remainingChunks.length === 0) {
        native.progress("uploading", -1, source.chunks, source.chunks);
        return;
      }
      if (response?.status !== 1 && response?.status !== 2) {
        throw new Error("Source audio upload was rejected");
      }
    }
  }
  throw new Error("Source audio upload was not confirmed");
}

export async function translate(inputJson: string): Promise<string> {
  try {
    const input: TranslationInput = JSON.parse(inputJson);
    const reference = videoReference(input);
    if (input.debug && input.service === "ccc") {
      native.log(`[FORK][ccc] translation request host: ${reference.host}`);
      native.log(`[FORK][ccc] translation request url: ${reference.url}`);
    }
    if (!Number.isFinite(input.duration) || input.duration <= 0) throw new Error("A finite video is required");
    if (!availableLangs.includes(input.requestLang) || !availableTTS.includes(input.responseLang)) {
      throw new Error("Unsupported translation language");
    }
    if (input.useLivelyVoice && (!input.apiToken || input.responseLang !== "ru")) {
      throw new Error("Lively voices require Yandex login and Russian target language");
    }
    // Native selects and validates the endpoint once; never fall back to the library's default host.
    if (!input.apiBaseUrl) throw new Error("VOT API endpoint was not provided");
    const client = new VOTClient({ host: input.apiBaseUrl, fetchFn: androidFetch, apiToken: input.apiToken });
    const url = reference.url;
    const deadline = Date.now() + MAX_WAIT_MS;
    let jobAccepted = false;
    let consecutivePollFailures = 0;
    let lastRemainingTime = -1;
    let uploadedTranslationId: string | undefined;
    let reprocessing = input.bypassCache ?? false;
    let legacyKick = false;
    native.progress(reprocessing ? "reprocessing" : "requesting", -1);
    while (Date.now() < deadline) {
      if (jobAccepted) native.progress("checking", lastRemainingTime);
      let response;
      try {
        response = await client.translateVideo({
        videoData: {
          ...reference, title: input.title,
          // The original fork's restore action uses this single legacy kick.
          duration: input.duration + (legacyKick && reprocessing ? 300 : 0),
        },
        requestLang: input.requestLang,
        responseLang: input.responseLang,
        extraOpts: {
          // The fork repeatedly calls translateVideo with the client's default firstRequest=true.
          firstRequest: true, videoTitle: input.title, useLivelyVoice: input.useLivelyVoice ?? false,
          bypassCache: reprocessing && !legacyKick,
          wasStream: legacyKick && reprocessing,
          forceSourceLang: legacyKick && reprocessing ? false : input.forceSourceLang ?? false,
        },
        shouldSendFailedAudio: false,
        });
      } catch (error) {
        if (reprocessing && !legacyKick && !jobAccepted && requestErrorData(error)?.status === VideoTranslationStatus.FAILED) {
          legacyKick = true;
          native.progress("reprocessing", -1);
          continue;
        }
        if (!jobAccepted || !isRetryablePollError(error)) throw error;
        const wait = Math.min(pollRetryDelay(error, consecutivePollFailures++), deadline - Date.now());
        if (wait <= 0) break;
        native.progress("retrying", lastRemainingTime, 0, -1, safeErrorDetail(error), Math.ceil(wait / 1000));
        await native.sleep(wait);
        continue;
      }
      jobAccepted = true;
      consecutivePollFailures = 0;
      if (response.translated && response.status === VideoTranslationStatus.FINISHED) {
        if (reprocessing && !uploadedTranslationId) {
          if (legacyKick) throw new ReprocessNotAccepted();
          legacyKick = true;
          jobAccepted = false;
          native.progress("reprocessing", -1);
          continue;
        }
        return JSON.stringify({ success: true, url: response.url });
      }
      if (response.status === VideoTranslationStatus.AUDIO_REQUESTED) {
        if (reference.host !== VideoService.youtube) throw new SourceAudioUnsupported();
        if (!response.translationId) throw new Error("Translation ID was not received");
        if (uploadedTranslationId !== response.translationId) {
          await uploadAudio(client, url, response.translationId);
          uploadedTranslationId = response.translationId;
          if (!legacyKick) reprocessing = false;
          native.progress("checking", lastRemainingTime);
          continue;
        }
        native.progress("checking", lastRemainingTime);
        await native.sleep(Math.max(0, Math.min(5000, deadline - Date.now())));
        continue;
      }
      if (response.status === VideoTranslationStatus.WAITING || response.status === VideoTranslationStatus.LONG_WAITING) {
        // Once queued, poll the real video; do not request another rebuild on every poll.
        reprocessing = false;
      }
      lastRemainingTime = response.remainingTime;
      native.progress("waiting", response.remainingTime);
      await native.sleep(Math.max(0, Math.min(deadline - Date.now(), 30000, Math.max(5000, response.remainingTime * 1000))));
    }
    throw new Error("Translation timed out after 30 minutes");
  } catch (error) {
    return JSON.stringify({
      success: false, error: safeErrorDetail(error),
      ...(error instanceof ReprocessNotAccepted ? { errorCode: "REPROCESS_NOT_ACCEPTED" } : {}),
      ...(error instanceof SourceAudioUnsupported ? { errorCode: "SOURCE_AUDIO_UNSUPPORTED" } : {}),
    });
  }
}
