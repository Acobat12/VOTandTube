// Anonymous, opt-in diagnostics. Prints no visitor values, cookies, tokens or signed media URLs.
import { randomBytes } from 'node:crypto';
if (!process.argv.includes('--live')) throw new Error('Explicit --live required');
const profile = process.argv.find((arg) => arg.startsWith('--profile='))?.split('=')[1] ?? 'upstream';
const profiles = {
  upstream: {
    version: '1.04', os: '26.6.0.23O770',
    ua: 'com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; US)',
  },
  headers: {
    version: '1.04', os: '26.6.0.23O770',
    ua: 'com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; US)',
    extraHeaders: true,
  },
  safari: {
    version: '1.02', os: '26.5.23O471',
    ua: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15',
    extraHeaders: true,
  },
  tv: {
    version: '7.20260707.07.00',
    ua: 'Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)',
    extraHeaders: true,
  },
};
const selected = profiles[profile];
if (!selected) throw new Error('Unknown profile');
const russian = process.argv.includes('--ru');
const videos = process.argv.filter((arg) => /^[\w-]{11}$/.test(arg));
if (!videos.length || videos.length > 3) throw new Error('Supply one to three public video IDs');
const host = process.argv.includes('--web-host') ? 'www.youtube.com' : 'youtubei.googleapis.com';
for (const videoId of videos) {
  const client = {
    clientName: 'VISIONOS', clientVersion: selected.version, clientScreen: 'WATCH', platform: 'MOBILE',
    deviceMake: 'Apple', deviceModel: 'RealityDevice17,1', osName: 'visionOS', osVersion: selected.os,
    hl: russian ? 'ru-RU' : 'en-US', gl: russian ? 'RU' : 'US', utcOffsetMinutes: 0,
  };
  const headers = { 'User-Agent': selected.ua, 'Content-Type': 'application/json', 'X-Goog-Api-Format-Version': '2', 'Accept-Language': 'en-US,en;q=0.9' };
  if (russian) {
    headers['User-Agent'] = selected.ua.replace('; US)', '; RU)');
    headers['Accept-Language'] = 'ru-RU,ru;q=0.9';
  }
  if (profile === 'tv') {
    for (const key of ['deviceMake', 'deviceModel', 'osName', 'osVersion', 'clientScreen', 'platform']) delete client[key];
    client.clientName = 'TVHTML5';
    client.userAgent = selected.ua;
    delete headers['X-Goog-Api-Format-Version'];
    headers.Origin = 'https://www.youtube.com';
    headers.Referer = 'https://www.youtube.com/';
  }
  if (selected.extraHeaders) Object.assign(headers, { 'X-YouTube-Client-Name': '101', 'X-YouTube-Client-Version': selected.version });
  if (profile === 'tv') headers['X-YouTube-Client-Name'] = '7';
  const body = () => ({ context: { client, request: { internalExperimentFlags: [], useSsl: true }, user: { lockedSafetyMode: false } } });
  try {
    const visitorResponse = await fetch(`https://www.youtube.com/youtubei/v1/${profile === 'tv' ? 'guide' : 'visitor_id'}?prettyPrint=false`, {
      method: 'POST', headers, body: JSON.stringify(body()), signal: AbortSignal.timeout(30000),
    });
    const visitorJson = await visitorResponse.json();
    client.visitorData = visitorJson.responseContext?.visitorData;
    console.log(JSON.stringify({ videoId, profile, endpoint: 'visitor_id', http: visitorResponse.status, visitorPresent: Boolean(client.visitorData) }));
    if (!client.visitorData) continue;
    if (selected.extraHeaders) headers['X-Goog-Visitor-Id'] = client.visitorData;
    let playbackContext;
    if (profile === 'tv') {
      const iframe = await (await fetch('https://www.youtube.com/iframe_api')).text();
      const player = iframe.match(/player\\?\/([a-f0-9]{8})\\?\//)?.[1];
      if (!player) throw new Error('Player identifier unavailable');
      const js = await (await fetch(`https://www.youtube.com/s/player/${player}/player_ias.vflset/en_GB/base.js`)).text();
      const timestamp = js.match(/signatureTimestamp[=:](\d+)/)?.[1];
      if (!timestamp) throw new Error('Signature timestamp unavailable');
      playbackContext = { contentPlaybackContext: { signatureTimestamp: Number(timestamp) } };
    }
    const cpn = randomBytes(12).toString('base64url');
    const response = await fetch(`https://${profile === 'tv' ? 'www.youtube.com' : host}/youtubei/v1/player?prettyPrint=false&t=${randomBytes(9).toString('base64url')}&id=${videoId}`, {
      method: 'POST', headers,
      body: JSON.stringify({ ...body(), videoId, cpn, contentCheckOk: true, racyCheckOk: true, ...(playbackContext ? { playbackContext } : {}) }),
      signal: AbortSignal.timeout(30000),
    });
    const json = await response.json();
    const streams = json.streamingData ?? {};
    console.log(JSON.stringify({
      videoId, profile, host, endpoint: 'player', http: response.status,
      status: json.playabilityStatus?.status, botChallenge: /a bot/.test(json.playabilityStatus?.reason ?? ''),
      matchingVideo: json.videoDetails?.videoId === videoId,
      formats: streams.formats?.length ?? 0, adaptiveFormats: streams.adaptiveFormats?.length ?? 0,
      directUrls: [...(streams.formats ?? []), ...(streams.adaptiveFormats ?? [])].filter((f) => f.url).length,
      sabr: Boolean(streams.serverAbrStreamingUrl), hls: Boolean(streams.hlsManifestUrl),
    }));
    if (process.argv.includes('--media') && json.playabilityStatus?.status === 'OK') {
      const formats = [...(streams.formats ?? []), ...(streams.adaptiveFormats ?? [])];
      for (const kind of ['audio/mp4', 'video/mp4']) {
        const format = formats.filter((f) => f.url && f.mimeType?.startsWith(kind)).sort((a, b) => a.bitrate - b.bitrate)[0];
        if (!format) continue;
        const size = Number(format.contentLength);
        const offsets = [0, Math.min(5 * 1024 * 1024, Math.floor(size / 2))];
        for (const start of offsets) {
          const media = await fetch(`${format.url}&cpn=${cpn}&range=${start}-${Math.min(size - 1, start + 4095)}`, {
            method: 'POST', headers: { 'User-Agent': selected.ua }, body: new Uint8Array([0x78, 0]), signal: AbortSignal.timeout(30000),
          });
          const bytes = (await media.arrayBuffer()).byteLength;
          console.log(JSON.stringify({ videoId, profile, kind, offset: start, mediaHttp: media.status, contentType: media.headers.get('content-type'), bytes }));
        }
      }
    }
  } catch (error) {
    console.log(JSON.stringify({ videoId, profile, transportFailure: error.name }));
    process.exitCode = 1;
  }
  await new Promise((resolve) => setTimeout(resolve, 1000));
}
