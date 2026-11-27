/* SPDX-License-Identifier: GPL-3.0-or-later */
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import okhttp3.CompressionInterceptor;
import okhttp3.Gzip;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.brotli.Brotli;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager;

/** Runs the actual APK dependency over Android's network without accessing app data. */
public final class ExtractorProbe extends Downloader {
    private final OkHttpClient client = new OkHttpClient.Builder()
            .readTimeout(30, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(new CompressionInterceptor(Brotli.INSTANCE, Gzip.INSTANCE)).build();
    private String lastVisitor;
    private String profile = "upstream";

    public static void main(String[] args) {
        ExtractorProbe probe = new ExtractorProbe();
        NewPipe.init(probe, new Localization("ru", "RU"), new ContentCountry("RU"));
        try {
            int count = 0;
            String service = "youtube";
            for (String id : args) {
                if (id.startsWith("--profile=")) { probe.profile = id.substring(10); continue; }
                if (id.startsWith("--service=")) { service = id.substring(10); continue; }
                if (++count > 3) throw new IllegalArgumentException("At most three public videos per probe");
                String pattern = service.equals("peertube") ? "[0-9a-f-]{36}"
                        : service.equals("ccc") ? "[A-Za-z0-9][A-Za-z0-9_-]*" : "[A-Za-z0-9_-]{11}";
                if (!id.matches(pattern)) throw new IllegalArgumentException("Invalid public ID");
                try {
                    StreamInfo info = service.equals("ccc")
                            ? StreamInfo.getInfo(ServiceList.MediaCCC, "https://media.ccc.de/v/" + id)
                            : service.equals("peertube")
                            ? StreamInfo.getInfo(ServiceList.PeerTube, "https://framatube.org/videos/watch/" + id)
                            : StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=" + id);
                    System.out.println("RESULT video=" + id + " audio=" + info.getAudioStreams().size()
                            + " video=" + info.getVideoStreams().size() + " videoOnly=" + info.getVideoOnlyStreams().size()
                            + " service=" + info.getServiceId() + " duration=" + info.getDuration()
                            + " language=" + info.getLanguageInfo());
                } catch (Exception error) {
                    System.out.println("RESULT video=" + id + " error=" + error.getClass().getSimpleName()
                            + " cause=" + (error.getCause() == null ? "none" : error.getCause().getClass().getSimpleName()));
                    // Stack frames contain code locations, not signed media URLs or account data.
                    for (int i = 0; i < Math.min(8, error.getStackTrace().length); i++) {
                        System.out.println("FRAME " + error.getStackTrace()[i]);
                    }
                }
            }
        } finally {
            probe.client.dispatcher().executorService().shutdown();
            probe.client.connectionPool().evictAll();
        }
    }

    @Override
    public Response execute(Request request) throws IOException {
        okhttp3.Request.Builder builder = new okhttp3.Request.Builder().url(request.url())
                .method(request.httpMethod(), request.dataToSend() == null ? null : RequestBody.create(request.dataToSend()))
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0");
        request.headers().forEach((name, values) -> {
            builder.removeHeader(name);
            values.forEach(value -> builder.addHeader(name, value));
        });
        okhttp3.Request outgoing = builder.build();
        String endpoint = outgoing.url().encodedPath();
        String summary = outgoing.url().host() + " " + endpoint;
        if (request.dataToSend() != null && endpoint.startsWith("/youtubei/")) {
            try {
                JsonObject body = JsonParser.object().from(new String(request.dataToSend(), StandardCharsets.UTF_8));
                JsonObject contextClient = body.getObject("context").getObject("client");
                String visitor = contextClient.getString("visitorData");
                if ("VISIONOS".equals(contextClient.getString("clientName"))) {
                    if (profile.equals("tv")) {
                        String ua = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)";
                        for (String field : new String[]{"clientScreen", "platform", "deviceMake", "deviceModel", "osName", "osVersion"}) contextClient.remove(field);
                        contextClient.put("clientName", "TVHTML5");
                        contextClient.put("clientVersion", "7.20260707.07.00");
                        contextClient.put("userAgent", ua);
                        if (endpoint.endsWith("/player")) {
                            JsonObject playback = new JsonObject();
                            playback.put("signatureTimestamp", YoutubeJavaScriptPlayerManager.getSignatureTimestamp(body.getString("videoId")));
                            JsonObject playbackContext = new JsonObject();
                            playbackContext.put("contentPlaybackContext", playback);
                            body.put("playbackContext", playbackContext);
                        }
                        builder.url(outgoing.url().newBuilder().host("www.youtube.com").build())
                                .removeHeader("X-Goog-Api-Format-Version")
                                .header("User-Agent", ua).header("X-YouTube-Client-Name", "7")
                                .header("X-YouTube-Client-Version", "7.20260707.07.00")
                                .header("Origin", "https://www.youtube.com").header("Referer", "https://www.youtube.com/");
                        if (endpoint.endsWith("/visitor_id")) builder.url(outgoing.url().newBuilder().host("www.youtube.com").encodedPath("/youtubei/v1/guide").build());
                        if (visitor != null) builder.header("X-Goog-Visitor-Id", visitor);
                        builder.method(request.httpMethod(), RequestBody.create(JsonWriter.string(body).getBytes(StandardCharsets.UTF_8)));
                    }
                    if (profile.equals("web-host") && endpoint.endsWith("/player")) {
                        builder.url(outgoing.url().newBuilder().host("www.youtube.com").build());
                    }
                    if (profile.equals("safari")) {
                        String ua = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15";
                        contextClient.put("clientVersion", "1.02");
                        contextClient.put("osVersion", "26.5.23O471");
                        contextClient.put("userAgent", ua);
                        builder.header("User-Agent", ua).method(request.httpMethod(), RequestBody.create(JsonWriter.string(body).getBytes(StandardCharsets.UTF_8)));
                    }
                    if (profile.equals("headers") || profile.equals("safari")) {
                        builder.header("X-YouTube-Client-Name", "101").header("X-YouTube-Client-Version", contextClient.getString("clientVersion"));
                        if (visitor != null) builder.header("X-Goog-Visitor-Id", visitor);
                    }
                    outgoing = builder.build();
                    endpoint = outgoing.url().encodedPath();
                    summary = outgoing.url().host() + " " + endpoint + " profile=" + profile;
                }
                summary += " client=" + contextClient.getString("clientName") + " version=" + contextClient.getString("clientVersion")
                        + " visitorPresent=" + (visitor != null) + " bootstrapMatches=" + (visitor != null && visitor.equals(lastVisitor))
                        + " headerNames=" + outgoing.headers().names()
                        + " visionUa=" + outgoing.header("User-Agent").startsWith("com.google.visionos.youtube/");
            } catch (Exception error) { throw new IOException("Probe preparation failed", error); }
        }
        try (okhttp3.Response response = client.newCall(outgoing).execute()) {
            String body = response.body().string();
            String status = "";
            if (endpoint.startsWith("/youtubei/")) {
                try {
                    JsonObject json = JsonParser.object().from(body);
                    if (endpoint.endsWith("/visitor_id") || endpoint.endsWith("/guide")) lastVisitor = json.getObject("responseContext").getString("visitorData");
                    JsonObject playability = json.getObject("playabilityStatus");
                    status = " playability=" + playability.getString("status", "none")
                            + " bot=" + playability.getString("reason", "").contains("a bot")
                            + " adaptive=" + json.getObject("streamingData").getArray("adaptiveFormats").size()
                            + " apiError=" + json.getObject("error").getString("status", "none");
                } catch (Exception ignored) { status = " responseUnparsed=true"; }
            }
            System.out.println("HTTP " + summary + " code=" + response.code() + status);
            return new Response(response.code(), response.message(), response.headers().toMultimap(), body, response.request().url().toString());
        }
    }
}
