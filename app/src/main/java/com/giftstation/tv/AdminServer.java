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
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

/**
 * 独立端口的开放管理页（默认 8090，自动在 8090-8099 中寻找可用端口）。
 * 提供宴会、礼物、媒体内容和循环背景音乐的管理接口；无登录，仅建议在可信局域网使用。
 */
public class AdminServer extends NanoHTTPD {
    private static final long MAX_BGM_BYTES = 50L * 1024L * 1024L;
    private static final String BGM_DIR = "bgm";

    private static Context appContext;
    private static AdminServer instance;
    private static int boundPort = 8090;

    private final Context context;

    private AdminServer(Context context, int port) {
        super(port);
        this.context = context.getApplicationContext();
    }

    public static synchronized void init(Context context) {
        if (instance != null) {
            return;
        }
        appContext = context.getApplicationContext();
        int saved = SettingsStore.getAdminPort();
        int start = (saved >= 8090 && saved <= 8099) ? saved : 8090;
        for (int i = 0; i < 10; i++) {
            int candidate = 8090 + ((start - 8090 + i) % 10);
            AdminServer server = new AdminServer(appContext, candidate);
            try {
                server.start(5000, true);
                instance = server;
                boundPort = candidate;
                SettingsStore.setAdminPort(candidate);
                return;
            } catch (IOException | RuntimeException e) {
                try {
                    server.stop();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static int getPort() {
        return boundPort;
    }

    public static String getUrl(Context context) {
        synchronized (AdminServer.class) {
            if (appContext == null && context != null) {
                appContext = context.getApplicationContext();
            }
            if (instance == null) {
                return null;
            }
        }
        String ip = ChannelManager.getLocalIp();
        if (ip == null) {
            return null;
        }
        return "http://" + ip + ":" + boundPort + "/";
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
                    return serveAsset("index.html", "text/html; charset=UTF-8");
                }
                if ("/style.css".equals(uri)) {
                    return serveAsset("style.css", "text/css; charset=UTF-8");
                }
                if ("/app.js".equals(uri)) {
                    return serveAsset("app.js", "application/javascript; charset=UTF-8");
                }
                if ("/favicon.ico".equals(uri)) {
                    return newFixedLengthResponse(Response.Status.NO_CONTENT, "image/x-icon", "");
                }
                if ("/api/state".equals(uri)) {
                    return state();
                }
                if ("/api/gifts".equals(uri) || "/api/gifts/list".equals(uri)) {
                    return listGifts(session);
                }
                if ("/api/gifts/media".equals(uri)) {
                    return giftMedia(session);
                }
                if ("/api/music/preset".equals(uri)) {
                    return presetMusic(session);
                }
                if ("/api/music/custom".equals(uri)) {
                    return customMusic(session);
                }
                return json(Response.Status.NOT_FOUND, obj("ok", false, "message", "页面不存在"));
            }
            if (Method.POST.equals(method)) {
                if ("/api/events/create".equals(uri)) {
                    return createEvent(session);
                }
                if ("/api/events/update".equals(uri)) {
                    return updateEvent(session);
                }
                if ("/api/events/delete".equals(uri)) {
                    return deleteEvent(session);
                }
                if ("/api/events/activate".equals(uri)) {
                    return activateEvent(session);
                }
                if ("/api/gifts/save".equals(uri)) {
                    return saveGift(session);
                }
                if ("/api/gifts/update".equals(uri)) {
                    return updateGift(session);
                }
                if ("/api/gifts/upload".equals(uri)) {
                    return uploadGift(session);
                }
                if ("/api/gifts/delete".equals(uri)) {
                    return deleteGift(session);
                }
                if ("/api/music/select".equals(uri)) {
                    return selectMusic(session);
                }
                if ("/api/music/upload".equals(uri)) {
                    return uploadMusic(session);
                }
                return json(Response.Status.NOT_FOUND, obj("ok", false, "message", "接口不存在"));
            }
            return json(Response.Status.METHOD_NOT_ALLOWED, obj("ok", false, "message", "不支持的请求方法"));
        } catch (Throwable t) {
            return error("服务器开小差了，请稍后重试");
        }
    }

    // ---------------------------------------------------------------------
    // 静态资源与状态
    // ---------------------------------------------------------------------

    private Response serveAsset(String name, String mime) throws IOException {
        InputStream input = context.getAssets().open("admin/" + name);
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

    private Response state() {
        long activeId = SettingsStore.getActiveBanquetId();
        JSONArray events = new JSONArray();
        for (Banquet banquet : BanquetStore.all()) {
            events.put(eventJson(banquet, activeId));
        }
        JSONArray themes = new JSONArray();
        for (GiftTheme theme : ThemeRegistry.all()) {
            JSONObject t = obj("id", theme.id(), "name", theme.displayName());
            try {
                t.put("wraps", wrapsJson(theme));
            } catch (Exception ignored) {
            }
            themes.put(t);
        }
        JSONArray presets = new JSONArray();
        for (MusicPresets.Preset preset : MusicPresets.all()) {
            presets.put(obj("id", preset.id, "name", preset.name));
        }
        boolean channel = ChannelManager.isChannelActive();
        String guestUrl = channel ? ChannelManager.getUrl() : null;
        JSONObject body = obj(
                "ok", true,
                "now", System.currentTimeMillis(),
                "activeId", activeId,
                "events", events,
                "themes", themes,
                "musicPresets", presets,
                "guestPort", SettingsStore.getChannelPort(),
                "guestUrl", guestUrl == null ? "" : guestUrl,
                "adminPort", boundPort
        );
        return json(Response.Status.OK, body);
    }

    private JSONObject eventJson(Banquet banquet, long activeId) {
        GiftTheme theme = ThemeRegistry.get(banquet.themeId);
        String bgmSource = banquet.bgmSource == null ? "" : banquet.bgmSource;
        String bgmName;
        String bgmUrl = "";
        if (bgmSource.startsWith("preset:")) {
            String presetId = bgmSource.substring("preset:".length());
            String name = MusicPresets.nameFor(presetId);
            bgmName = name == null ? "无" : name;
            bgmUrl = name == null ? "" : "/api/music/preset?id=" + presetId;
        } else if (bgmSource.startsWith("file:")) {
            bgmName = banquet.bgmName == null || banquet.bgmName.isEmpty()
                    ? "自定义背景音乐" : banquet.bgmName;
            bgmUrl = "/api/music/custom?eventId=" + banquet.id;
        } else {
            bgmName = "无";
        }
        JSONObject object = obj(
                "id", banquet.id,
                "name", banquet.name == null ? "" : banquet.name,
                "theme", theme.id(),
                "themeName", theme.displayName(),
                "prepareStart", banquet.prepareStart,
                "prepareEnd", banquet.prepareEnd,
                "unlockAt", banquet.unlockAt,
                "bgmSource", bgmSource,
                "bgmName", bgmName,
                "bgmUrl", bgmUrl,
                "createdAt", banquet.createdAt,
                "giftCount", BlessingStore.countForEvent(banquet.id),
                "bowCount", BlessingStore.countTypeForEvent(banquet.id, Blessing.TYPE_BOW),
                "active", banquet.id == activeId,
                "channelActive", banquet.id == activeId && ChannelManager.isChannelActive()
        );
        return object;
    }

    private JSONObject giftJson(Blessing blessing, Banquet event) {
        GiftTheme theme = ThemeRegistry.get(event.themeId);
        WrapStyle wrap = theme.resolveWrap(blessing.wrapId);
        String filePath = blessing.filePath == null ? "" : blessing.filePath;
        String mediaUrl = "";
        String mime = "";
        if (!filePath.isEmpty()) {
            mediaUrl = "/api/gifts/media?id=" + blessing.id;
            mime = mimeFor(extensionOf(filePath), blessing.type);
        }
        return obj(
                "id", blessing.id,
                "eventId", blessing.eventId,
                "type", blessing.type,
                "sender", blessing.sender == null ? "" : blessing.sender,
                "message", blessing.message == null ? "" : blessing.message,
                "wrapId", wrap.id,
                "wrapName", wrap.name,
                "time", blessing.time,
                "durationMs", blessing.durationMs,
                "mediaUrl", mediaUrl,
                "mime", mime
        );
    }

    private Response listGifts(IHTTPSession session) {
        Map<String, String> params = session.getParms();
        long eventId = BlessingServer.parseLong(params.get("eventId"), SettingsStore.getActiveBanquetId());
        Banquet event = BanquetStore.get(eventId);
        if (event == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        java.util.List<Blessing> items = BlessingStore.allForEvent(eventId);
        java.util.Collections.sort(items, new java.util.Comparator<Blessing>() {
            @Override
            public int compare(Blessing a, Blessing b) {
                return Long.compare(b.time, a.time);
            }
        });
        JSONArray gifts = new JSONArray();
        for (Blessing blessing : items) {
            gifts.put(giftJson(blessing, event));
        }
        JSONObject body = obj("ok", true, "eventId", eventId, "gifts", gifts);
        return json(Response.Status.OK, body);
    }

    // ---------------------------------------------------------------------
    // 宴会 CRUD
    // ---------------------------------------------------------------------

    private Response createEvent(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        String name = BlessingServer.clean(params.get("name"), 16);
        if (name.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "请填写宴会名称");
        }
        String themeParam = params.get("theme");
        GiftTheme theme = ThemeRegistry.get(themeParam);
        if (themeParam == null || !theme.id().equals(themeParam)) {
            return error(Response.Status.BAD_REQUEST, "主题不存在");
        }
        long start = BlessingServer.parseLong(params.get("prepareStart"), 0L);
        long end = BlessingServer.parseLong(params.get("prepareEnd"), 0L);
        long unlock = BlessingServer.parseLong(params.get("unlockAt"), 0L);
        String timeError = validateTimes(start, end, unlock);
        if (timeError != null) {
            return error(Response.Status.BAD_REQUEST, timeError);
        }
        String bgmSource = params.get("bgmSource");
        String bgmName = "";
        if (bgmSource != null && bgmSource.startsWith("preset:")) {
            String presetId = bgmSource.substring("preset:".length());
            String presetName = MusicPresets.nameFor(presetId);
            if (presetName == null) {
                return error(Response.Status.BAD_REQUEST, "背景音乐不存在");
            }
            bgmSource = "preset:" + presetId;
            bgmName = presetName;
        } else {
            bgmSource = "";
        }
        long now = System.currentTimeMillis();
        Banquet banquet = new Banquet(0L, name, theme.id(), start, end, unlock,
                bgmSource, bgmName, now);
        BanquetStore.create(banquet);
        return json(Response.Status.OK, obj("ok", true, "id", banquet.id,
                "event", eventJson(banquet, SettingsStore.getActiveBanquetId())));
    }

    private Response updateEvent(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        Banquet existing = BanquetStore.get(id);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        String name = BlessingServer.clean(params.get("name"), 16);
        if (name.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "请填写宴会名称");
        }
        String themeParam = params.get("theme");
        GiftTheme theme = ThemeRegistry.get(themeParam);
        if (themeParam == null || !theme.id().equals(themeParam)) {
            return error(Response.Status.BAD_REQUEST, "主题不存在");
        }
        long start = BlessingServer.parseLong(params.get("prepareStart"), 0L);
        long end = BlessingServer.parseLong(params.get("prepareEnd"), 0L);
        long unlock = BlessingServer.parseLong(params.get("unlockAt"), 0L);
        String timeError = validateTimes(start, end, unlock);
        if (timeError != null) {
            return error(Response.Status.BAD_REQUEST, timeError);
        }
        Banquet updated = existing.copy();
        updated.name = name;
        updated.themeId = theme.id();
        updated.prepareStart = start;
        updated.prepareEnd = end;
        updated.unlockAt = unlock;
        BanquetStore.update(updated);
        if (SettingsStore.getActiveBanquetId() == id) {
            ChannelManager.onEventChanged();
        }
        return json(Response.Status.OK, obj("ok", true,
                "event", eventJson(updated, SettingsStore.getActiveBanquetId())));
    }

    private Response deleteEvent(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        if (BanquetStore.get(id) == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        boolean removed = BanquetStore.delete(id);
        if (!removed) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        return json(Response.Status.OK, obj("ok", true,
                "activeId", SettingsStore.getActiveBanquetId()));
    }

    private Response activateEvent(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        if (BanquetStore.get(id) == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        long current = SettingsStore.getActiveBanquetId();
        if (current != id) {
            ChannelManager.close();
            BanquetStore.activate(id);
        }
        return json(Response.Status.OK, obj("ok", true,
                "activeId", SettingsStore.getActiveBanquetId()));
    }

    private static String validateTimes(long start, long end, long unlock) {
        if (start < 0L || end < 0L || unlock < 0L) {
            return "时间不能为负数";
        }
        if ((start > 0L) != (end > 0L)) {
            return "请同时设置布置开始和布置截止时间";
        }
        if (start > 0L && end <= start) {
            return "布置截止时间必须晚于布置开始时间";
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // 礼物 CRUD
    // ---------------------------------------------------------------------

    private Response saveGift(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        long eventId = BlessingServer.parseLong(params.get("eventId"), 0L);
        String type = params.get("type");
        if (!Blessing.TYPE_TEXT.equals(type) && !Blessing.TYPE_BOW.equals(type)) {
            return error(Response.Status.BAD_REQUEST, "不支持的礼物类型");
        }
        Banquet event;
        Blessing existing = null;
        if (id > 0L) {
            existing = BlessingStore.find(id);
            if (existing == null) {
                return error(Response.Status.NOT_FOUND, "礼物不存在");
            }
            if (eventId > 0L && eventId != existing.eventId) {
                return error(Response.Status.BAD_REQUEST, "礼物不属于这场宴会");
            }
            eventId = existing.eventId;
            event = BanquetStore.get(eventId);
        } else {
            event = BanquetStore.get(eventId);
            if (event == null) {
                return error(Response.Status.NOT_FOUND, "宴会不存在");
            }
        }
        if (event == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        String sender = BlessingServer.clean(params.get("sender"), 24);
        if (sender.isEmpty()) {
            sender = "匿名朋友";
        }
        String message = BlessingServer.clean(params.get("message"), 300);
        if (Blessing.TYPE_TEXT.equals(type) && message.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "文字礼物需要填写祝福语");
        }
        if (Blessing.TYPE_BOW.equals(type) && message.isEmpty()) {
            message = "膜拜";
        }
        String wrapId = BlessingServer.resolveWrapId(params.get("wrap"), event.themeId);
        if (existing == null) {
            long newId = BlessingStore.nextId();
            Blessing gift = new Blessing(newId, type, sender, message, null,
                    System.currentTimeMillis(), wrapId, 0L, eventId);
            BlessingStore.add(gift);
            return json(Response.Status.OK, obj("ok", true, "gift", giftJson(gift, event)));
        }
        String oldFile = existing.filePath;
        Blessing updated = new Blessing(existing.id, type, sender, message, null,
                existing.time, wrapId, 0L, existing.eventId);
        BlessingStore.update(updated);
        if (oldFile != null && !oldFile.isEmpty()) {
            try {
                new File(oldFile).delete();
            } catch (Exception ignored) {
            }
        }
        return json(Response.Status.OK, obj("ok", true, "gift", giftJson(updated, event)));
    }

    private Response updateGift(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        Blessing existing = BlessingStore.find(id);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "礼物不存在");
        }
        Banquet event = BanquetStore.get(existing.eventId);
        if (event == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        String sender = BlessingServer.clean(params.get("sender"), 24);
        if (sender.isEmpty()) {
            sender = "匿名朋友";
        }
        String message = BlessingServer.clean(params.get("message"), 300);
        if (Blessing.TYPE_TEXT.equals(existing.type) && message.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "文字礼物需要填写祝福语");
        }
        if (Blessing.TYPE_BOW.equals(existing.type) && message.isEmpty()) {
            message = "膜拜";
        }
        String wrapId = BlessingServer.resolveWrapId(params.get("wrap"), event.themeId);
        Blessing updated = new Blessing(existing.id, existing.type, sender, message,
                existing.filePath, existing.time, wrapId, existing.durationMs, existing.eventId);
        BlessingStore.update(updated);
        return json(Response.Status.OK, obj("ok", true, "gift", giftJson(updated, event)));
    }

    private Response uploadGift(IHTTPSession session) throws Exception {
        Map<String, String> params = session.getParms();
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        long eventId = BlessingServer.parseLong(params.get("eventId"), 0L);
        String type = params.get("type");
        if (!Blessing.TYPE_IMAGE.equals(type) && !Blessing.TYPE_VIDEO.equals(type)
                && !Blessing.TYPE_AUDIO.equals(type)) {
            return error(Response.Status.BAD_REQUEST, "不支持的礼物类型");
        }
        Blessing existing = null;
        Banquet event;
        if (id > 0L) {
            existing = BlessingStore.find(id);
            if (existing == null) {
                return error(Response.Status.NOT_FOUND, "礼物不存在");
            }
            if (eventId > 0L && eventId != existing.eventId) {
                return error(Response.Status.BAD_REQUEST, "礼物不属于这场宴会");
            }
            eventId = existing.eventId;
            event = BanquetStore.get(eventId);
        } else {
            event = BanquetStore.get(eventId);
        }
        if (event == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        long limit = BlessingServer.maxBytesFor(type);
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
            temp = File.createTempFile("admin_", ".upload", context.getCacheDir());
            long total = BlessingServer.copyBody(session.getInputStream(), temp, limit,
                    session.getHeaders());
            if (total < 0L) {
                temp.delete();
                if (total == -1L) {
                    return tooLarge(type);
                }
                return error(Response.Status.BAD_REQUEST, "无法确定文件大小，请重新选择文件上传");
            }
            if (total == 0L) {
                temp.delete();
                return error(Response.Status.BAD_REQUEST, "没有收到文件内容");
            }
            String mimeHeader = session.getHeaders().get("content-type");
            String extension = BlessingServer.detectExtension(
                    BlessingServer.readHead(temp), type, mimeHeader);
            if (extension == null) {
                temp.delete();
                return error(Response.Status.BAD_REQUEST, unsupportedMessage(type));
            }
            File dir = new File(context.getFilesDir(), BlessingServer.MEDIA_DIR);
            if (!dir.exists() && !dir.mkdirs()) {
                temp.delete();
                return error(Response.Status.INTERNAL_ERROR, "无法保存文件");
            }
            long giftId = existing != null ? existing.id : BlessingStore.nextId();
            File dest = new File(dir, "blessing_" + giftId + "_" + System.currentTimeMillis()
                    + "." + extension);
            if (!temp.renameTo(dest)) {
                copyFile(temp, dest);
                temp.delete();
            }
            String sender = BlessingServer.clean(params.get("sender"), 24);
            if (sender.isEmpty()) {
                sender = "匿名朋友";
            }
            String message = BlessingServer.clean(params.get("message"), 300);
            String wrapId = BlessingServer.resolveWrapId(params.get("wrap"), event.themeId);
            long durationMs = BlessingServer.parseLong(params.get("durationMs"), 0L);
            durationMs = Math.max(0L, Math.min(durationMs, 6L * 60L * 60L * 1000L));
            Blessing saved;
            if (existing != null) {
                String oldFile = existing.filePath;
                saved = new Blessing(existing.id, type, sender, message, dest.getAbsolutePath(),
                        existing.time, wrapId, Blessing.TYPE_AUDIO.equals(type) ? durationMs : 0L,
                        existing.eventId);
                BlessingStore.update(saved);
                if (oldFile != null && !oldFile.isEmpty() && !oldFile.equals(dest.getAbsolutePath())) {
                    try {
                        new File(oldFile).delete();
                    } catch (Exception ignored) {
                    }
                }
            } else {
                saved = new Blessing(giftId, type, sender, message, dest.getAbsolutePath(),
                        System.currentTimeMillis(), wrapId,
                        Blessing.TYPE_AUDIO.equals(type) ? durationMs : 0L, eventId);
                BlessingStore.add(saved);
            }
            return json(Response.Status.OK, obj("ok", true, "gift", giftJson(saved, event)));
        } catch (Exception e) {
            if (temp != null) {
                temp.delete();
            }
            return error(Response.Status.INTERNAL_ERROR, "上传失败，请确认文件格式和网络");
        }
    }

    private Response deleteGift(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        if (BlessingStore.find(id) == null) {
            return error(Response.Status.NOT_FOUND, "礼物不存在");
        }
        BlessingStore.remove(id);
        return json(Response.Status.OK, obj("ok", true));
    }

    private Response giftMedia(IHTTPSession session) throws IOException {
        Map<String, String> params = session.getParms();
        long id = BlessingServer.parseLong(params.get("id"), 0L);
        Blessing gift = BlessingStore.find(id);
        if (gift == null || gift.filePath == null || gift.filePath.isEmpty()) {
            return error(Response.Status.NOT_FOUND, "媒体不存在");
        }
        File file = new File(gift.filePath);
        if (!file.exists() || !file.isFile()) {
            return error(Response.Status.NOT_FOUND, "媒体不存在");
        }
        String mime = mimeFor(extensionOf(gift.filePath), gift.type);
        return serveFile(file, mime, session);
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
        return error(Response.Status.BAD_REQUEST, message);
    }

    private static String unsupportedMessage(String type) {
        if (Blessing.TYPE_IMAGE.equals(type)) {
            return "暂不支持该图片格式，请使用 JPG / PNG / GIF / WebP";
        }
        if (Blessing.TYPE_AUDIO.equals(type)) {
            return "暂不支持该音频格式，请使用 MP3 / M4A / AAC / WAV / OGG / FLAC / AMR / 3GP";
        }
        return "暂不支持该视频格式，请使用 MP4（H.264）/ WebM / 3GP";
    }

    // ---------------------------------------------------------------------
    // 背景音乐
    // ---------------------------------------------------------------------

    private Response selectMusic(IHTTPSession session) throws Exception {
        Map<String, String> params = formParams(session);
        long eventId = BlessingServer.parseLong(params.get("eventId"), 0L);
        Banquet existing = BanquetStore.get(eventId);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        String preset = params.get("preset");
        String source = "";
        String name = "";
        if (preset != null && !preset.isEmpty()) {
            if (preset.startsWith("preset:")) {
                preset = preset.substring("preset:".length());
            }
            String presetName = MusicPresets.nameFor(preset);
            if (presetName == null) {
                return error(Response.Status.BAD_REQUEST, "预置背景音乐不存在");
            }
            source = "preset:" + preset;
            name = presetName;
        }
        String oldSource = existing.bgmSource;
        Banquet updated = existing.copy();
        updated.bgmSource = source;
        updated.bgmName = name;
        BanquetStore.update(updated);
        BanquetStore.cleanupUnusedBgmSource(oldSource);
        return json(Response.Status.OK, obj("ok", true,
                "event", eventJson(updated, SettingsStore.getActiveBanquetId())));
    }

    private Response uploadMusic(IHTTPSession session) throws Exception {
        Map<String, String> params = session.getParms();
        long eventId = BlessingServer.parseLong(params.get("eventId"), 0L);
        Banquet existing = BanquetStore.get(eventId);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "宴会不存在");
        }
        String declaredLength = session.getHeaders().get("content-length");
        if (declaredLength != null) {
            try {
                if (Long.parseLong(declaredLength.trim()) > MAX_BGM_BYTES) {
                    return error(Response.Status.BAD_REQUEST, "背景音乐不能超过 50MB");
                }
            } catch (NumberFormatException ignored) {
            }
        }
        File temp = null;
        try {
            temp = File.createTempFile("bgm_", ".upload", context.getCacheDir());
            long total = BlessingServer.copyBody(session.getInputStream(), temp, MAX_BGM_BYTES,
                    session.getHeaders());
            if (total < 0L) {
                temp.delete();
                if (total == -1L) {
                    return error(Response.Status.BAD_REQUEST, "背景音乐不能超过 50MB");
                }
                return error(Response.Status.BAD_REQUEST, "无法确定文件大小，请重新选择文件上传");
            }
            if (total == 0L) {
                temp.delete();
                return error(Response.Status.BAD_REQUEST, "没有收到文件内容");
            }
            String extension = BlessingServer.detectExtension(BlessingServer.readHead(temp),
                    Blessing.TYPE_AUDIO, session.getHeaders().get("content-type"));
            if (extension == null) {
                temp.delete();
                return error(Response.Status.BAD_REQUEST,
                        "暂不支持该音频格式，请使用 MP3 / M4A / AAC / WAV / OGG / FLAC / 3GP");
            }
            File dir = new File(context.getFilesDir(), BGM_DIR);
            if (!dir.exists() && !dir.mkdirs()) {
                temp.delete();
                return error(Response.Status.INTERNAL_ERROR, "无法保存背景音乐");
            }
            File dest = new File(dir, "bgm_" + eventId + "_" + System.currentTimeMillis()
                    + "." + extension);
            if (!temp.renameTo(dest)) {
                copyFile(temp, dest);
                temp.delete();
            }
            String displayName = sanitizeFileName(params.get("name"));
            if (displayName.isEmpty()) {
                displayName = "自定义背景音乐";
            }
            String oldSource = existing.bgmSource;
            Banquet updated = existing.copy();
            updated.bgmSource = "file:" + dest.getAbsolutePath();
            updated.bgmName = displayName;
            BanquetStore.update(updated);
            BanquetStore.cleanupUnusedBgmSource(oldSource);
            return json(Response.Status.OK, obj("ok", true,
                    "event", eventJson(updated, SettingsStore.getActiveBanquetId())));
        } catch (Exception e) {
            if (temp != null) {
                temp.delete();
            }
            return error(Response.Status.INTERNAL_ERROR, "背景音乐上传失败，请稍后重试");
        }
    }

    private Response presetMusic(IHTTPSession session) throws IOException {
        Map<String, String> params = session.getParms();
        String id = params.get("id");
        MusicPresets.Preset preset = MusicPresets.find(id);
        if (preset == null) {
            return error(Response.Status.NOT_FOUND, "背景音乐不存在");
        }
        InputStream input = context.getResources().openRawResource(preset.resId);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        try {
            while ((read = input.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
        } finally {
            input.close();
        }
        return serveBytes(buffer.toByteArray(), "audio/wav", session);
    }

    private Response customMusic(IHTTPSession session) throws IOException {
        Map<String, String> params = session.getParms();
        long eventId = BlessingServer.parseLong(params.get("eventId"), 0L);
        Banquet event = BanquetStore.get(eventId);
        if (event == null || event.bgmSource == null || !event.bgmSource.startsWith("file:")) {
            return error(Response.Status.NOT_FOUND, "背景音乐不存在");
        }
        File file = new File(event.bgmSource.substring("file:".length()));
        if (!file.exists() || !file.isFile()) {
            return error(Response.Status.NOT_FOUND, "背景音乐不存在");
        }
        String mime = mimeFor(extensionOf(file.getName()), "audio");
        return serveFile(file, mime, session);
    }

    // ---------------------------------------------------------------------
    // 媒体流（支持 HTTP Range，便于 <video>/<audio> 预览和拖动）
    // ---------------------------------------------------------------------

    private Response serveFile(File file, String mime, IHTTPSession session) throws IOException {
        long length = file.length();
        String range = session.getHeaders().get("range");
        if (range == null || range.trim().isEmpty()) {
            InputStream input = new FileInputStream(file);
            Response response = newFixedLengthResponse(Response.Status.OK, mime, input, length);
            response.addHeader("Accept-Ranges", "bytes");
            response.addHeader("Cache-Control", "no-cache");
            return response;
        }
        long[] bounds = parseRange(range, length);
        if (bounds == null) {
            Response response = newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE,
                    "text/plain", "range not satisfiable");
            response.addHeader("Content-Range", "bytes */" + length);
            return response;
        }
        long start = bounds[0];
        long end = bounds[1];
        long partLength = end - start + 1L;
        FileInputStream input = new FileInputStream(file);
        skipFully(input, start);
        Response response = newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mime,
                input, partLength);
        response.addHeader("Content-Range", "bytes " + start + "-" + end + "/" + length);
        response.addHeader("Accept-Ranges", "bytes");
        response.addHeader("Cache-Control", "no-cache");
        return response;
    }

    private Response serveBytes(byte[] data, String mime, IHTTPSession session) {
        String range = session.getHeaders().get("range");
        if (range == null || range.trim().isEmpty()) {
            Response response = newFixedLengthResponse(Response.Status.OK, mime,
                    new ByteArrayInputStream(data), data.length);
            response.addHeader("Accept-Ranges", "bytes");
            return response;
        }
        long[] bounds = parseRange(range, data.length);
        if (bounds == null) {
            Response response = newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE,
                    "text/plain", "range not satisfiable");
            response.addHeader("Content-Range", "bytes */" + data.length);
            return response;
        }
        int start = (int) bounds[0];
        int length = (int) (bounds[1] - bounds[0] + 1L);
        Response response = newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mime,
                new ByteArrayInputStream(data, start, length), length);
        response.addHeader("Content-Range",
                "bytes " + bounds[0] + "-" + bounds[1] + "/" + data.length);
        response.addHeader("Accept-Ranges", "bytes");
        return response;
    }

    private static long[] parseRange(String header, long length) {
        if (header == null || !header.startsWith("bytes=") || length <= 0L) {
            return null;
        }
        String spec = header.substring("bytes=".length()).trim();
        int comma = spec.indexOf(',');
        if (comma >= 0) {
            spec = spec.substring(0, comma).trim();
        }
        int dash = spec.indexOf('-');
        if (dash < 0) {
            return null;
        }
        String first = spec.substring(0, dash).trim();
        String last = spec.substring(dash + 1).trim();
        try {
            long start;
            long end;
            if (first.isEmpty()) {
                long suffix = Long.parseLong(last);
                if (suffix <= 0L) {
                    return null;
                }
                start = Math.max(0L, length - suffix);
                end = length - 1L;
            } else {
                start = Long.parseLong(first);
                end = last.isEmpty() ? length - 1L : Long.parseLong(last);
            }
            if (start < 0L || start >= length) {
                return null;
            }
            if (end < start) {
                return null;
            }
            end = Math.min(end, length - 1L);
            return new long[]{start, end};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void skipFully(InputStream input, long bytes) throws IOException {
        long remaining = bytes;
        while (remaining > 0L) {
            long skipped = input.skip(remaining);
            if (skipped <= 0L) {
                if (input.read() == -1) {
                    return;
                }
                remaining--;
            } else {
                remaining -= skipped;
            }
        }
    }

    // ---------------------------------------------------------------------
    // 通用工具
    // ---------------------------------------------------------------------

    private Map<String, String> formParams(IHTTPSession session) throws Exception {
        String contentType = session.getHeaders().get("content-type");
        if (Method.POST.equals(session.getMethod()) && contentType != null
                && contentType.toLowerCase(Locale.US).contains("application/x-www-form-urlencoded")) {
            session.parseBody(new HashMap<String, String>());
        }
        return session.getParms();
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

    private static String sanitizeFileName(String name) {
        if (name == null) {
            return "";
        }
        String result = name.replace('\\', '/');
        int slash = result.lastIndexOf('/');
        if (slash >= 0) {
            result = result.substring(slash + 1);
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < result.length() && builder.length() < 80; i++) {
            char c = result.charAt(i);
            if (c >= 0x20 && c != 0x7F) {
                builder.append(c);
            }
        }
        return builder.toString().trim();
    }

    private static String extensionOf(String path) {
        if (path == null) {
            return "";
        }
        int dot = path.lastIndexOf('.');
        if (dot < 0 || dot == path.length() - 1) {
            return "";
        }
        return path.substring(dot + 1).toLowerCase(Locale.US);
    }

    private static String mimeFor(String ext, String type) {
        switch (ext) {
            case "jpg":
            case "jpeg":
                return "image/jpeg";
            case "png":
                return "image/png";
            case "gif":
                return "image/gif";
            case "webp":
                return "image/webp";
            case "mp4":
                return "video/mp4";
            case "webm":
                return Blessing.TYPE_AUDIO.equals(type) ? "audio/webm" : "video/webm";
            case "3gp":
            case "3g2":
                return Blessing.TYPE_AUDIO.equals(type) ? "audio/3gpp" : "video/3gpp";
            case "mp3":
                return "audio/mpeg";
            case "m4a":
                return "audio/mp4";
            case "aac":
                return "audio/aac";
            case "wav":
                return "audio/wav";
            case "ogg":
                return "audio/ogg";
            case "flac":
                return "audio/flac";
            case "amr":
                return "audio/amr";
            default:
                return "application/octet-stream";
        }
    }

    private static JSONArray wrapsJson(GiftTheme theme) {
        JSONArray array = new JSONArray();
        for (WrapStyle style : theme.wraps()) {
            array.put(obj(
                    "id", style.id,
                    "name", style.name,
                    "box", style.colorHex(style.boxColor),
                    "lid", style.colorHex(style.lidColor),
                    "ribbon", style.colorHex(style.ribbonColor),
                    "pattern", style.pattern
            ));
        }
        return array;
    }

    private Response json(Response.Status status, JSONObject body) {
        Response response = newFixedLengthResponse(status, "application/json; charset=UTF-8",
                body.toString());
        response.addHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        if (status != Response.Status.OK) {
            response.addHeader("Connection", "close");
        }
        return response;
    }

    private Response error(String message) {
        return error(Response.Status.INTERNAL_ERROR, message);
    }

    private Response error(Response.Status status, String message) {
        return json(status, obj("ok", false, "message", message));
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
