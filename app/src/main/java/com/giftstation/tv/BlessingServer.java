package com.giftstation.tv;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

/**
 * TV 端本地 HTTP 服务：托管手机祝福页面，并接收文字 / 图片 / 视频 / 音频祝福。
 */
public class BlessingServer extends NanoHTTPD {
    public static final long MAX_IMAGE_BYTES = 20L * 1024L * 1024L;
    public static final long MAX_AUDIO_BYTES = 80L * 1024L * 1024L;
    public static final long MAX_VIDEO_BYTES = 300L * 1024L * 1024L;
    static final String MEDIA_DIR = "blessing_media";

    private final Context appContext;

    public BlessingServer(Context context, int port) {
        super(port);
        this.appContext = context.getApplicationContext();
    }

    @Override
    public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        if (uri == null) {
            uri = "/";
        }
        Method method = session.getMethod();
        try {
            if (Method.GET.equals(method)) {
                if ("/".equals(uri) || "/index.html".equals(uri)) {
                    return serveAsset("www/index.html", "text/html; charset=UTF-8");
                }
                if ("/style.css".equals(uri)) {
                    return serveAsset("www/style.css", "text/css; charset=UTF-8");
                }
                if ("/app.js".equals(uri)) {
                    return serveAsset("www/app.js", "application/javascript; charset=UTF-8");
                }
                if ("/favicon.ico".equals(uri)) {
                    return newFixedLengthResponse(Response.Status.NO_CONTENT, "image/x-icon", "");
                }
                if ("/api/status".equals(uri)) {
                    return status();
                }
                return json(Response.Status.NOT_FOUND, obj("ok", false, "message", "页面不存在"));
            }
            if (Method.POST.equals(method)) {
                if ("/api/text".equals(uri)) {
                    return handleText(session);
                }
                if ("/api/bow".equals(uri)) {
                    return handleBow(session);
                }
                if ("/api/upload".equals(uri)) {
                    return handleUpload(session);
                }
                return json(Response.Status.NOT_FOUND, obj("ok", false, "message", "接口不存在"));
            }
            return json(Response.Status.METHOD_NOT_ALLOWED, obj("ok", false, "message", "不支持的请求方法"));
        } catch (Throwable t) {
            return json(Response.Status.INTERNAL_ERROR,
                    obj("ok", false, "message", "服务器开小差了，请稍后重试"));
        }
    }

    private Response serveAsset(String name, String mime) throws IOException {
        InputStream input = appContext.getAssets().open(name);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] data = new byte[8192];
        int read;
        try {
            while ((read = input.read(data)) != -1) {
                buffer.write(data, 0, read);
            }
        } finally {
            input.close();
        }
        byte[] bytes = buffer.toByteArray();
        Response response = newFixedLengthResponse(Response.Status.OK, mime,
                new ByteArrayInputStream(bytes), bytes.length);
        response.addHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        return response;
    }

    private Response status() {
        long now = System.currentTimeMillis();
        boolean active = ChannelManager.isChannelActive();
        Banquet event = BanquetStore.getActive();
        long start = event == null ? 0L : event.prepareStart;
        long end = event == null ? 0L : event.prepareEnd;
        long unlockAt = event == null ? 0L : event.unlockAt;
        GiftTheme theme = ThemeRegistry.get(event == null
                ? ThemeRegistry.defaultThemeId() : event.themeId);
        int bowCount = event == null ? 0 : BlessingStore.countTypeForEvent(event.id, Blessing.TYPE_BOW);
        int blessingCount = event == null ? 0 : BlessingStore.countForEvent(event.id);
        String eventName = event == null ? "" : event.name;
        JSONObject body = obj(
                "ok", true,
                "active", active,
                "open", active && now >= start && now < end,
                "layoutStart", start,
                "layoutEnd", end,
                "unlockAt", unlockAt,
                "serverNow", now,
                "remainingMs", active ? Math.max(0L, end - now) : 0L,
                "bowCount", bowCount,
                "blessingCount", blessingCount,
                "eventName", eventName,
                "theme", theme.id(),
                "themeName", theme.displayName(),
                "title", eventName,
                "maxImageBytes", MAX_IMAGE_BYTES,
                "maxAudioBytes", MAX_AUDIO_BYTES,
                "maxVideoBytes", MAX_VIDEO_BYTES
        );
        try {
            body.put("wraps", wrapsJson(theme));
        } catch (Exception ignored) {
        }
        return json(Response.Status.OK, body);
    }

    private Response gate() {
        long now = System.currentTimeMillis();
        Banquet event = BanquetStore.getActive();
        if (!ChannelManager.isChannelActive() || event == null) {
            return json(Response.Status.FORBIDDEN, obj("ok", false, "message", "礼物布置通道尚未开启"));
        }
        if (now < event.prepareStart) {
            return json(Response.Status.FORBIDDEN, obj("ok", false, "message", "还没到布置礼物的时间，请稍后再来"));
        }
        if (now >= event.prepareEnd) {
            return json(Response.Status.FORBIDDEN, obj("ok", false, "message", "布置礼物的时间已经结束"));
        }
        return null;
    }

    private Response handleText(IHTTPSession session) {
        Response blocked = gate();
        if (blocked != null) {
            return blocked;
        }
        Map<String, String> params = session.getParms();
        Banquet event = BanquetStore.getActive();
        if (event == null) {
            return json(Response.Status.FORBIDDEN, obj("ok", false, "message", "礼物布置通道尚未开启"));
        }
        String sender = clean(params.get("sender"), 24);
        if (sender.isEmpty()) {
            sender = "匿名朋友";
        }
        String message = clean(params.get("message"), 300);
        if (message.isEmpty()) {
            return json(Response.Status.BAD_REQUEST, obj("ok", false, "message", "祝福内容不能为空"));
        }
        String wrapId = resolveWrapId(params.get("wrap"), event.themeId);
        Blessing blessing = BlessingStore.addNew(
                event.id, Blessing.TYPE_TEXT, sender, message, null, wrapId, 0L);
        return json(Response.Status.OK, obj(
                "ok", true, "id", blessing.id, "wrap", wrapId, "message", "礼物已送达"));
    }

    private synchronized Response handleBow(IHTTPSession session) {
        Response blocked = gate();
        if (blocked != null) {
            return blocked;
        }
        Banquet event = BanquetStore.getActive();
        if (event == null) {
            return json(Response.Status.FORBIDDEN, obj("ok", false, "message", "礼物布置通道尚未开启"));
        }
        String sender = clean(session.getParms().get("sender"), 24);
        if (sender.isEmpty()) {
            sender = "匿名朋友";
        }
        String wrapId = resolveWrapId(session.getParms().get("wrap"), event.themeId);
        BlessingStore.addNew(event.id, Blessing.TYPE_BOW, sender, "膜拜", null, wrapId, 0L);
        int count = BlessingStore.countTypeForEvent(event.id, Blessing.TYPE_BOW);
        return json(Response.Status.OK, obj(
                "ok", true, "message", "膜拜成功", "wrap", wrapId, "bowCount", count));
    }

    private Response handleUpload(IHTTPSession session) {
        Response blocked = gate();
        if (blocked != null) {
            return blocked;
        }
        Map<String, String> params = session.getParms();
        Banquet event = BanquetStore.getActive();
        if (event == null) {
            return json(Response.Status.FORBIDDEN, obj("ok", false, "message", "礼物布置通道尚未开启"));
        }
        String type = clean(params.get("type"), 10);
        if (!Blessing.TYPE_IMAGE.equals(type) && !Blessing.TYPE_VIDEO.equals(type)
                && !Blessing.TYPE_AUDIO.equals(type)) {
            return json(Response.Status.BAD_REQUEST, obj("ok", false, "message", "不支持的祝福类型"));
        }
        String sender = clean(params.get("sender"), 24);
        if (sender.isEmpty()) {
            sender = "匿名朋友";
        }
        String wrapId = resolveWrapId(params.get("wrap"), event.themeId);
        long durationMs = parseLong(params.get("durationMs"), 0L);
        durationMs = Math.max(0L, Math.min(durationMs, 6L * 60L * 60L * 1000L));
        long limit = maxBytesFor(type);
        String declaredLength = session.getHeaders().get("content-length");
        if (declaredLength != null) {
            try {
                if (Long.parseLong(declaredLength.trim()) > limit) {
                    return tooLarge(type);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        File temp = null;
        try {
            temp = File.createTempFile("blessing_", ".upload", appContext.getCacheDir());
            long total = copyBody(session.getInputStream(), temp, limit, session.getHeaders());
            if (total < 0) {
                temp.delete();
                if (total == -1L) {
                    return tooLarge(type);
                }
                return json(Response.Status.BAD_REQUEST,
                        obj("ok", false, "message", "无法确定文件大小，请重新选择文件上传"));
            }
            if (total == 0) {
                temp.delete();
                return json(Response.Status.BAD_REQUEST, obj("ok", false, "message", "没有收到文件内容"));
            }
            String mime = session.getHeaders().get("content-type");
            String extension = detectExtension(readHead(temp), type, mime);
            if (extension == null) {
                temp.delete();
                return json(Response.Status.BAD_REQUEST,
                        obj("ok", false, "message", unsupportedMessage(type)));
            }
            File dir = new File(appContext.getFilesDir(), MEDIA_DIR);
            if (!dir.exists() && !dir.mkdirs()) {
                temp.delete();
                return json(Response.Status.INTERNAL_ERROR, obj("ok", false, "message", "无法保存文件"));
            }
            long id = BlessingStore.nextId();
            File dest = new File(dir, "blessing_" + id + "." + extension);
            if (!temp.renameTo(dest)) {
                copyFile(temp, dest);
                temp.delete();
            }
            Blessing blessing = BlessingStore.add(new Blessing(
                    id, type, sender, "", dest.getAbsolutePath(), System.currentTimeMillis(),
                    wrapId, Blessing.TYPE_AUDIO.equals(type) ? durationMs : 0L, event.id));
            return json(Response.Status.OK, obj(
                    "ok", true, "id", blessing.id, "wrap", wrapId, "message", "礼物已送达"));
        } catch (Exception e) {
            if (temp != null) {
                temp.delete();
            }
            return json(Response.Status.INTERNAL_ERROR,
                    obj("ok", false, "message", "上传失败，请确认手机与电视在同一个网络"));
        }
    }

    /**
     * 读取原始上传内容。不能用 read() 直到 -1：HTTP/1.1 keep-alive 连接不会在请求体后关闭，
     * 那样会一直阻塞到连接超时。优先按 Content-Length 精确读取，其次支持 chunked。
     * 返回 -1 表示超过大小限制，-2 表示无法确定内容长度。
     */
    static long copyBody(InputStream input, File outputFile, long limit, Map<String, String> headers)
            throws IOException {
        String contentLength = headers.get("content-length");
        if (contentLength != null && !contentLength.trim().isEmpty()) {
            long expected;
            try {
                expected = Long.parseLong(contentLength.trim());
            } catch (NumberFormatException e) {
                return -2L;
            }
            if (expected < 0L || expected > limit) {
                return -1L;
            }
            return copyFixed(input, outputFile, expected);
        }
        String transferEncoding = headers.get("transfer-encoding");
        if (transferEncoding != null
                && transferEncoding.toLowerCase(Locale.US).contains("chunked")) {
            return copyChunked(input, outputFile, limit);
        }
        return -2L;
    }

    private static long copyFixed(InputStream input, File outputFile, long length) throws IOException {
        try (OutputStream output = new FileOutputStream(outputFile)) {
            byte[] buffer = new byte[64 * 1024];
            long remaining = length;
            while (remaining > 0L) {
                int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                if (read == -1) {
                    throw new IOException("unexpected end of stream");
                }
                output.write(buffer, 0, read);
                remaining -= read;
            }
        }
        return length;
    }

    private static long copyChunked(InputStream input, File outputFile, long limit) throws IOException {
        long total = 0L;
        try (OutputStream output = new FileOutputStream(outputFile)) {
            byte[] buffer = new byte[64 * 1024];
            while (true) {
                String line = readAsciiLine(input);
                if (line == null) {
                    throw new IOException("bad chunked body");
                }
                int semicolon = line.indexOf(';');
                if (semicolon >= 0) {
                    line = line.substring(0, semicolon);
                }
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                long chunkSize;
                try {
                    chunkSize = Long.parseLong(line, 16);
                } catch (NumberFormatException e) {
                    throw new IOException("bad chunk size");
                }
                if (chunkSize == 0L) {
                    String trailer;
                    do {
                        trailer = readAsciiLine(input);
                    } while (trailer != null && !trailer.isEmpty());
                    break;
                }
                total += chunkSize;
                if (total > limit) {
                    return -1L;
                }
                long remaining = chunkSize;
                while (remaining > 0L) {
                    int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (read == -1) {
                        throw new IOException("unexpected end of chunk");
                    }
                    output.write(buffer, 0, read);
                    remaining -= read;
                }
                String delimiter = readAsciiLine(input);
                if (delimiter == null || !delimiter.isEmpty()) {
                    throw new IOException("bad chunk delimiter");
                }
            }
        }
        return total;
    }

    private static String readAsciiLine(InputStream input) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int current;
        while ((current = input.read()) != -1) {
            if (current == '\n') {
                break;
            }
            if (current != '\r') {
                buffer.write(current);
            }
            if (buffer.size() > 1024) {
                throw new IOException("line too long");
            }
        }
        if (current == -1 && buffer.size() == 0) {
            return null;
        }
        return new String(buffer.toByteArray(), "US-ASCII");
    }

    private static void copyFile(File source, File dest) throws IOException {
        try (InputStream input = new FileInputStream(source);
             OutputStream output = new FileOutputStream(dest)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        }
    }

    static byte[] readHead(File file) throws IOException {
        byte[] head = new byte[32];
        int total = 0;
        try (InputStream input = new FileInputStream(file)) {
            while (total < head.length) {
                int read = input.read(head, total, head.length - total);
                if (read == -1) {
                    break;
                }
                total += read;
            }
        }
        return head;
    }

    static long maxBytesFor(String type) {
        if (Blessing.TYPE_IMAGE.equals(type)) {
            return MAX_IMAGE_BYTES;
        }
        if (Blessing.TYPE_AUDIO.equals(type)) {
            return MAX_AUDIO_BYTES;
        }
        return MAX_VIDEO_BYTES;
    }

    private Response tooLarge(String type) {
        String message;
        if (Blessing.TYPE_IMAGE.equals(type)) {
            message = "图片太大了，请选择不超过 20MB 的图片";
        } else if (Blessing.TYPE_AUDIO.equals(type)) {
            message = "音频太大了，请选择不超过 80MB 的音频";
        } else {
            message = "视频太大了，请选择不超过 300MB 的视频";
        }
        return json(Response.Status.BAD_REQUEST, obj("ok", false, "message", message));
    }

    private static String unsupportedMessage(String type) {
        if (Blessing.TYPE_IMAGE.equals(type)) {
            return "暂不支持该图片格式，请使用 JPG / PNG / GIF / WebP";
        }
        if (Blessing.TYPE_AUDIO.equals(type)) {
            return "暂不支持该音频格式，请使用 MP3 / M4A / AAC / WAV / OGG / FLAC / AMR / 3GP";
        }
        return "暂不支持该视频格式，请使用 MP4（H.264）或 WebM";
    }

    private static JSONArray wrapsJson(GiftTheme theme) {
        JSONArray array = new JSONArray();
        try {
            for (WrapStyle style : theme.wraps()) {
                JSONObject object = obj(
                        "id", style.id,
                        "name", style.name,
                        "box", style.colorHex(style.boxColor),
                        "lid", style.colorHex(style.lidColor),
                        "ribbon", style.colorHex(style.ribbonColor),
                        "pattern", style.pattern
                );
                array.put(object);
            }
        } catch (Exception ignored) {
        }
        return array;
    }

    static String resolveWrapId(String requested, String themeId) {
        GiftTheme theme = ThemeRegistry.get(themeId);
        if (requested != null) {
            for (WrapStyle style : theme.wraps()) {
                if (style.id.equals(requested)) {
                    return style.id;
                }
            }
        }
        return theme.defaultWrapId();
    }

    static long parseLong(String value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    static String detectExtension(byte[] head, String type, String mime) {
        if (head == null) {
            return null;
        }
        boolean jpeg = head.length >= 3
                && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF;
        boolean png = head.length >= 8
                && (head[0] & 0xFF) == 0x89 && matches(head, 1, "PNG");
        boolean gif = matches(head, 0, "GIF8");
        boolean webp = head.length >= 12 && matches(head, 0, "RIFF") && matches(head, 8, "WEBP");
        boolean ftyp = head.length >= 12 && matches(head, 4, "ftyp");
        boolean ebml = head.length >= 4 && (head[0] & 0xFF) == 0x1A
                && (head[1] & 0xFF) == 0x45 && (head[2] & 0xFF) == 0xDF && (head[3] & 0xFF) == 0xA3;
        boolean ogg = matches(head, 0, "OggS");
        boolean wav = head.length >= 12 && matches(head, 0, "RIFF") && matches(head, 8, "WAVE");
        boolean mp3Tag = matches(head, 0, "ID3");
        boolean mpegSync = head.length >= 2 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xE0) == 0xE0;
        boolean flac = matches(head, 0, "fLaC");

        if (Blessing.TYPE_IMAGE.equals(type)) {
            if (jpeg) {
                return "jpg";
            }
            if (png) {
                return "png";
            }
            if (gif) {
                return "gif";
            }
            if (webp) {
                return "webp";
            }
            return null;
        }

        if (Blessing.TYPE_AUDIO.equals(type)) {
            if (ftyp) {
                String brand = new String(head, 8, 4, java.nio.charset.Charset.forName("US-ASCII"));
                if (brand.startsWith("3gp") || brand.startsWith("3g2")) {
                    return "3gp";
                }
                return "m4a";
            }
            if (matches(head, 0, "#!AMR")) {
                return "amr";
            }
            if (ebml) {
                return "webm";
            }
            if (wav) {
                return "wav";
            }
            if (ogg) {
                return "ogg";
            }
            if (flac) {
                return "flac";
            }
            if (mp3Tag) {
                return "mp3";
            }
            if (mpegSync) {
                // ADTS AAC 的 layer 位为 00；MP3 的 layer 位不为 00
                return (head[1] & 0x06) == 0 ? "aac" : "mp3";
            }
            return null;
        }

        if (Blessing.TYPE_VIDEO.equals(type)) {
            if (ebml) {
                return "webm";
            }
            if (ftyp) {
                String brand = new String(head, 8, 4, java.nio.charset.Charset.forName("US-ASCII"));
                if ("qt  ".equals(brand) || "M4A ".equals(brand)) {
                    return null;
                }
                return brand.startsWith("3gp") ? "3gp" : "mp4";
            }
            return null;
        }
        return null;
    }

    private static boolean matches(byte[] data, int offset, String ascii) {
        if (data == null) {
            return false;
        }
        byte[] expected = ascii.getBytes(java.nio.charset.Charset.forName("US-ASCII"));
        if (offset < 0 || offset + expected.length > data.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (data[offset + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    static String clean(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t') {
                builder.append(' ');
            } else if (c >= 0x20 && c != 0x7F) {
                builder.append(c);
            }
        }
        String result = builder.toString().trim();
        if (result.length() > maxLength) {
            result = result.substring(0, maxLength);
        }
        return result;
    }

    private Response json(Response.Status status, JSONObject body) {
        Response response = newFixedLengthResponse(status, "application/json; charset=UTF-8", body.toString());
        response.addHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        if (status != Response.Status.OK) {
            response.addHeader("Connection", "close");
        }
        return response;
    }

    private static JSONObject obj(Object... keyValues) {
        JSONObject object = new JSONObject();
        try {
            for (int i = 0; i + 1 < keyValues.length; i += 2) {
                object.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
            }
        } catch (Exception ignored) {
        }
        return object;
    }
}
