package com.xware;

import android.content.Context;
import android.util.Base64;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * X-WARE Android Bridge
 *
 * JavaScript에서 window.Android.postMessage(json) 을 호출하면
 * 이 클래스의 postMessage() 메서드가 실행됩니다.
 *
 * 지원 기능:
 *   - search  : YouTube InnerTube API 검색
 *   - suggest : YouTube 자동완성
 *   - fetchLyrics : lrclib.net 가사 검색
 *   - overlayMode, setTitle 등 UI 관련 (무시 또는 처리)
 */
public class AndroidBridge {

    private static final String TAG = "XWareBridge";

    private final Context  mContext;
    private final WebView  mWebView;
    private final ExecutorService mExecutor;

    // ── HTTP 헤더 ──────────────────────────────────────────────
    private static final String YT_KEY       = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8";
    private static final String YT_SEARCH_URL =
        "https://www.youtube.com/youtubei/v1/search?key=" + YT_KEY + "&prettyPrint=false";
    private static final String USER_AGENT   =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";

    public AndroidBridge(Context context, WebView webView) {
        mContext  = context;
        mWebView  = webView;
        mExecutor = Executors.newCachedThreadPool();
    }

    /** JS → Java 메시지 수신 */
    @JavascriptInterface
    public void postMessage(String json) {
        try {
            JSONObject msg = new JSONObject(json);
            String type = msg.optString("type", "");
            String id   = msg.optString("id", "0");

            switch (type) {
                case "search":
                    String query = msg.optString("query", "");
                    mExecutor.execute(() -> doSearch(query, id));
                    break;

                case "suggest":
                    String sq = msg.optString("query", "");
                    mExecutor.execute(() -> doSuggest(sq, id));
                    break;

                case "fetchLyrics":
                    String title    = msg.optString("title", "");
                    String channel  = msg.optString("channel", "");
                    double duration = msg.optDouble("duration", 0.0);
                    mExecutor.execute(() -> doFetchLyrics(title, channel, duration, id));
                    break;

                case "overlayMode":
                case "setTitle":
                case "overlayLyrics":
                case "drag":
                case "minimize":
                case "maximize":
                case "close":
                    // Android에서는 무시 (네이티브 창 컨트롤 없음)
                    break;

                default:
                    Log.w(TAG, "알 수 없는 메시지 타입: " + type);
            }
        } catch (JSONException e) {
            Log.e(TAG, "JSON 파싱 오류: " + e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════
    //   YouTube InnerTube 검색
    // ════════════════════════════════════════════════════════════
    private void doSearch(String query, String callbackId) {
        try {
            JSONObject body = new JSONObject();
            JSONObject ctx  = new JSONObject();
            JSONObject client = new JSONObject();
            client.put("clientName", "WEB");
            client.put("clientVersion", "2.20240101.00.00");
            client.put("hl", "ko");
            client.put("gl", "KR");
            ctx.put("client", client);
            body.put("context", ctx);
            body.put("query", query);
            body.put("params", "EgIQAQ%3D%3D");

            HttpURLConnection conn = openConn(YT_SEARCH_URL, "POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("X-YouTube-Client-Name", "1");
            conn.setRequestProperty("X-YouTube-Client-Version", "2.20240101.00.00");
            conn.setRequestProperty("Origin", "https://www.youtube.com");
            conn.setRequestProperty("Referer", "https://www.youtube.com/");

            byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(data.length);
            try (OutputStream os = conn.getOutputStream()) { os.write(data); }

            String json = readResponse(conn);
            JSONArray tracks = parseSearchResults(json);

            JSONObject result = new JSONObject();
            result.put("type", "searchResult");
            result.put("id", callbackId);
            result.put("success", true);
            result.put("tracks", tracks);
            sendToJs(result.toString());

        } catch (Exception e) {
            Log.e(TAG, "검색 오류: " + e.getMessage());
            sendError("searchResult", callbackId, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════
    //   YouTube 자동완성
    // ════════════════════════════════════════════════════════════
    private void doSuggest(String query, String callbackId) {
        try {
            String encoded = URLEncoder.encode(query, "UTF-8");
            String url = "https://suggestqueries.google.com/complete/search" +
                         "?client=firefox&ds=yt&q=" + encoded + "&hl=ko";

            HttpURLConnection conn = openConn(url, "GET");
            String json = readResponse(conn);

            // 응답: ["query", ["sug1","sug2",...]]
            JSONArray arr  = new JSONArray(json);
            JSONArray sugs = arr.getJSONArray(1);
            JSONArray result = new JSONArray();
            for (int i = 0; i < Math.min(sugs.length(), 8); i++) {
                String s = sugs.optString(i, "");
                if (!s.isEmpty()) result.put(s);
            }

            JSONObject res = new JSONObject();
            res.put("type", "suggestResult");
            res.put("id", callbackId);
            res.put("success", true);
            res.put("suggestions", result);
            sendToJs(res.toString());

        } catch (Exception e) {
            Log.e(TAG, "자동완성 오류: " + e.getMessage());
            sendError("suggestResult", callbackId, e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════
    //   lrclib.net 가사 검색
    // ════════════════════════════════════════════════════════════
    private void doFetchLyrics(String rawTitle, String channel, double ytDuration, String callbackId) {
        try {
            String cleanTitle  = cleanTitle(rawTitle);
            String cleanArtist = cleanArtist(channel);

            JSONArray results = searchLrclib(cleanTitle + " " + cleanArtist);
            if (results == null || results.length() == 0)
                results = searchLrclib(cleanTitle);
            if (results == null || results.length() == 0) {
                sendLyricsEmpty(callbackId);
                return;
            }

            // syncedLyrics 있는 항목만 수집
            String bestLrc = null;
            double bestDiff = Double.MAX_VALUE;

            for (int i = 0; i < results.length(); i++) {
                JSONObject item = results.getJSONObject(i);
                String lrc = item.optString("syncedLyrics", "");
                if (lrc.isEmpty()) continue;

                double lrcDur = getLrcLastTimestamp(lrc);
                if (lrcDur <= 0) lrcDur = item.optDouble("duration", 0.0);

                if (ytDuration > 0 && lrcDur > 0) {
                    double diff = Math.abs(lrcDur - ytDuration);
                    if (diff < bestDiff) { bestDiff = diff; bestLrc = lrc; }
                } else if (bestLrc == null) {
                    bestLrc = lrc;
                }
            }

            if (bestLrc == null) { sendLyricsEmpty(callbackId); return; }

            JSONArray lines = parseLrc(bestLrc);
            JSONObject res  = new JSONObject();
            res.put("type", "lyricsResult");
            res.put("id", callbackId);
            res.put("success", true);
            res.put("lines", lines);
            sendToJs(res.toString());

        } catch (Exception e) {
            Log.e(TAG, "가사 오류: " + e.getMessage());
            sendLyricsEmpty(callbackId);
        }
    }

    private JSONArray searchLrclib(String query) {
        try {
            String encoded = URLEncoder.encode(query, "UTF-8");
            String url = "https://lrclib.net/api/search?q=" + encoded;
            HttpURLConnection conn = openConn(url, "GET");
            String json = readResponse(conn);
            return new JSONArray(json);
        } catch (Exception e) {
            Log.e(TAG, "lrclib 검색 오류: " + e.getMessage());
            return new JSONArray();
        }
    }

    private double getLrcLastTimestamp(String lrc) {
        double last = 0;
        Pattern p = Pattern.compile("^\\[(\\d+):(\\d+)\\.(\\d+)\\]");
        for (String line : lrc.split("\n")) {
            Matcher m = p.matcher(line.trim());
            if (!m.find()) continue;
            String ms = (m.group(3) + "000").substring(0, 3);
            double t = Integer.parseInt(m.group(1)) * 60.0
                     + Integer.parseInt(m.group(2))
                     + Integer.parseInt(ms) / 1000.0;
            if (t > last) last = t;
        }
        return last;
    }

    private JSONArray parseLrc(String lrc) throws JSONException {
        java.util.List<double[]> times = new java.util.ArrayList<>();
        java.util.List<String>   texts = new java.util.ArrayList<>();

        Pattern p = Pattern.compile("^\\[(\\d+):(\\d+)\\.(\\d+)\\](.*)");
        for (String line : lrc.split("\n")) {
            Matcher m = p.matcher(line.trim());
            if (!m.matches()) continue;
            String ms   = (m.group(3) + "000").substring(0, 3);
            double t    = Integer.parseInt(m.group(1)) * 60.0
                        + Integer.parseInt(m.group(2))
                        + Integer.parseInt(ms) / 1000.0;
            String text = m.group(4).trim();
            if (text.isEmpty()) continue;
            times.add(new double[]{t});
            texts.add(text);
        }

        // 시간 순 정렬
        java.util.List<Integer> idx = new java.util.ArrayList<>();
        for (int i = 0; i < times.size(); i++) idx.add(i);
        idx.sort((a, b) -> Double.compare(times.get(a)[0], times.get(b)[0]));

        JSONArray arr = new JSONArray();
        for (int i = 0; i < idx.size(); i++) {
            int j    = idx.get(i);
            double s = times.get(j)[0];
            double e = i + 1 < idx.size() ? times.get(idx.get(i + 1))[0] : s + 5.0;
            JSONObject obj = new JSONObject();
            obj.put("start", s);
            obj.put("end",   e);
            obj.put("text",  texts.get(j));
            arr.put(obj);
        }
        return arr;
    }

    // ════════════════════════════════════════════════════════════
    //   YouTube 검색 결과 파싱
    // ════════════════════════════════════════════════════════════
    private JSONArray parseSearchResults(String json) throws JSONException {
        JSONArray list = new JSONArray();
        JSONObject doc = new JSONObject(json);

        JSONArray sections = doc
            .getJSONObject("contents")
            .getJSONObject("twoColumnSearchResultsRenderer")
            .getJSONObject("primaryContents")
            .getJSONObject("sectionListRenderer")
            .getJSONArray("contents");

        for (int si = 0; si < sections.length() && list.length() < 20; si++) {
            JSONObject sec = sections.getJSONObject(si);
            if (!sec.has("itemSectionRenderer")) continue;
            JSONArray items = sec.getJSONObject("itemSectionRenderer")
                                 .optJSONArray("contents");
            if (items == null) continue;

            for (int ii = 0; ii < items.length() && list.length() < 20; ii++) {
                JSONObject item = items.getJSONObject(ii);
                if (!item.has("videoRenderer")) continue;
                JSONObject vr = item.getJSONObject("videoRenderer");

                String id = vr.optString("videoId", "");
                if (id.isEmpty()) continue;

                String title = "";
                try { title = vr.getJSONObject("title").getJSONArray("runs").getJSONObject(0).getString("text"); } catch (Exception ignored) {}

                String ch = "";
                if (vr.has("ownerText")) {
                    try { ch = vr.getJSONObject("ownerText").getJSONArray("runs").getJSONObject(0).getString("text"); } catch (Exception ignored) {}
                } else if (vr.has("shortBylineText")) {
                    try { ch = vr.getJSONObject("shortBylineText").getJSONArray("runs").getJSONObject(0).getString("text"); } catch (Exception ignored) {}
                }

                String durStr = "";
                try { durStr = vr.getJSONObject("lengthText").getString("simpleText"); } catch (Exception ignored) {}

                if (!isMusicVideo(title, ch, vr)) continue;

                JSONObject track = new JSONObject();
                track.put("id",      id);
                track.put("title",   title);
                track.put("channel", ch);
                track.put("dur",     parseDur(durStr));
                track.put("thumb",   "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg");
                list.put(track);
            }
        }
        return list;
    }

    private boolean isMusicVideo(String title, String ch, JSONObject vr) {
        String tl = title.toLowerCase();
        String cl = ch.toLowerCase();
        if (cl.contains("vevo") || cl.contains("topic") || cl.contains("music") ||
            cl.contains("records") || cl.contains("entertainment") ||
            cl.contains("sound")   || cl.contains("audio") || cl.contains("official")) return true;
        if (tl.contains("official") || tl.contains(" mv") || tl.contains("m/v") ||
            tl.contains("music video") || tl.contains("audio") || tl.contains("lyrics") ||
            tl.contains("lyric")   || tl.contains("visualizer") || tl.contains("live") ||
            tl.contains("performance") || tl.contains("concert")) return true;
        if (vr.has("ownerBadges")) return true;
        String durStr = "";
        try { durStr = vr.getJSONObject("lengthText").getString("simpleText"); } catch (Exception ignored) {}
        return parseDur(durStr) >= 60;
    }

    private int parseDur(String s) {
        if (s == null || s.isEmpty()) return 0;
        String[] p = s.split(":");
        try {
            return p.length == 3 ? Integer.parseInt(p[0]) * 3600 + Integer.parseInt(p[1]) * 60 + Integer.parseInt(p[2])
                 : p.length == 2 ? Integer.parseInt(p[0]) * 60  + Integer.parseInt(p[1]) : 0;
        } catch (Exception e) { return 0; }
    }

    // ════════════════════════════════════════════════════════════
    //   제목/아티스트 클리닝
    // ════════════════════════════════════════════════════════════
    private String cleanTitle(String t) {
        t = t.replaceAll("(?i)\\((?:official|mv|m/v|video|audio|lyrics?|visualizer|live|performance|hd|4k)[^)]*\\)", "").trim();
        t = t.replaceAll("(?i)\\[(?:official|mv|m/v|video|audio|lyrics?|visualizer|live|performance|hd|4k)[^\\]]*\\]", "").trim();
        t = t.replaceAll("(?i)\\s*[-|]\\s*(official|mv|lyrics?|audio|video)\\s*$", "").trim();
        t = t.replaceAll("(?i)\\s*[\\(\\[]?feat\\..*$", "").trim();
        return t;
    }
    private String cleanArtist(String c) {
        c = c.replaceAll("(?i)\\s*[-·]\\s*Topic\\s*$", "").trim();
        c = c.replaceAll("(?i)VEVO$", "").trim();
        c = c.replaceAll("(?i)\\s*(Records|Entertainment|Music|Official)\\s*$", "").trim();
        return c;
    }

    // ════════════════════════════════════════════════════════════
    //   HTTP 유틸
    // ════════════════════════════════════════════════════════════
    private HttpURLConnection openConn(String urlStr, String method) throws IOException {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("User-Agent",      USER_AGENT);
        conn.setRequestProperty("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.8");
        conn.setRequestProperty("Accept-Encoding", "gzip, deflate");
        if ("POST".equals(method)) conn.setDoOutput(true);
        return conn;
    }

    private String readResponse(HttpURLConnection conn) throws IOException {
        int code = conn.getResponseCode();
        java.io.InputStream is = (code >= 400) ? conn.getErrorStream() : conn.getInputStream();
        String enc = conn.getHeaderField("Content-Encoding");

        if ("gzip".equalsIgnoreCase(enc)) {
            is = new java.util.zip.GZIPInputStream(is);
        }

        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }

    // ════════════════════════════════════════════════════════════
    //   JS 응답 전송
    // ════════════════════════════════════════════════════════════
    private void sendToJs(final String json) {
        // Base64 인코딩으로 특수문자 이스케이프 문제 방지
        String b64 = Base64.encodeToString(
            json.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        final String script =
            "window.__xw && window.__xw(atob('" + b64 + "'))";

        mWebView.post(() -> mWebView.evaluateJavascript(script, null));
    }

    private void sendError(String type, String callbackId, String error) {
        try {
            JSONObject res = new JSONObject();
            res.put("type", type);
            res.put("id", callbackId);
            res.put("success", false);
            res.put("error", error != null ? error : "오류");
            sendToJs(res.toString());
        } catch (JSONException ignored) {}
    }

    private void sendLyricsEmpty(String callbackId) {
        try {
            JSONObject res = new JSONObject();
            res.put("type", "lyricsResult");
            res.put("id", callbackId);
            res.put("success", false);
            res.put("lines", new JSONArray());
            sendToJs(res.toString());
        } catch (JSONException ignored) {}
    }

    public void shutdown() {
        mExecutor.shutdown();
    }
}
