package com.giftstation.tv;

import org.json.JSONException;
import org.json.JSONObject;

public class Blessing {
    public static final String TYPE_TEXT = "text";
    public static final String TYPE_IMAGE = "image";
    public static final String TYPE_VIDEO = "video";
    public static final String TYPE_AUDIO = "audio";
    public static final String TYPE_BOW = "bow";

    public long id;
    public String type;
    public String sender;
    public String message;
    public String filePath;
    public long time;
    /** 所属宴会 id；旧版本数据为 0，启动时会迁移到当前宴会。 */
    public long eventId;
    /** 发送端选择的礼物包装样式 id；旧数据为空时使用当前主题的默认包装。 */
    public String wrapId;
    /** 语音消息时长（毫秒）；0 表示未知或非语音。 */
    public long durationMs;

    public Blessing() {
    }

    public Blessing(long id, String type, String sender, String message, String filePath, long time) {
        this(id, type, sender, message, filePath, time, null, 0L, 0L);
    }

    public Blessing(long id, String type, String sender, String message, String filePath, long time,
                    String wrapId, long durationMs) {
        this(id, type, sender, message, filePath, time, wrapId, durationMs, 0L);
    }

    public Blessing(long id, String type, String sender, String message, String filePath, long time,
                    String wrapId, long durationMs, long eventId) {
        this.id = id;
        this.type = type;
        this.sender = sender;
        this.message = message;
        this.filePath = filePath;
        this.time = time;
        this.eventId = eventId;
        this.wrapId = wrapId;
        this.durationMs = durationMs;
    }

    public JSONObject toJson() {
        JSONObject object = new JSONObject();
        try {
            object.put("id", id);
            object.put("type", type);
            object.put("sender", sender == null ? "" : sender);
            object.put("message", message == null ? "" : message);
            object.put("filePath", filePath == null ? "" : filePath);
            object.put("time", time);
            object.put("eventId", eventId);
            object.put("wrapId", wrapId == null ? "" : wrapId);
            object.put("durationMs", durationMs);
        } catch (JSONException e) {
            throw new RuntimeException(e);
        }
        return object;
    }

    public static Blessing fromJson(JSONObject object) {
        Blessing blessing = new Blessing();
        blessing.id = object.optLong("id");
        blessing.type = object.optString("type", TYPE_TEXT);
        blessing.sender = object.optString("sender", "");
        blessing.message = object.optString("message", "");
        blessing.filePath = object.optString("filePath", "");
        if (blessing.filePath.isEmpty()) {
            blessing.filePath = null;
        }
        blessing.time = object.optLong("time", 0L);
        blessing.eventId = object.optLong("eventId", 0L);
        blessing.wrapId = object.optString("wrapId", "");
        if (blessing.wrapId.isEmpty()) {
            blessing.wrapId = null;
        }
        blessing.durationMs = object.optLong("durationMs", 0L);
        return blessing;
    }

    public String displayText() {
        String who = sender == null || sender.trim().isEmpty() ? "匿名朋友" : sender;
        if (TYPE_TEXT.equals(type)) {
            return "来自 " + who + "：" + (message == null ? "" : message);
        }
        if (TYPE_BOW.equals(type)) {
            return who + " 正在膜拜";
        }
        if (TYPE_IMAGE.equals(type)) {
            return who + " 送来了图片祝福";
        }
        if (TYPE_VIDEO.equals(type)) {
            return who + " 送来了视频祝福";
        }
        if (TYPE_AUDIO.equals(type)) {
            return who + " 送来了语音礼物";
        }
        return "";
    }

    public String mediaLabel() {
        String who = sender == null || sender.trim().isEmpty() ? "匿名朋友" : sender;
        String what;
        if (TYPE_IMAGE.equals(type)) {
            what = "图片";
        } else if (TYPE_VIDEO.equals(type)) {
            what = "视频";
        } else if (TYPE_AUDIO.equals(type)) {
            what = "语音";
        } else {
            what = "";
        }
        String label = "来自 " + who + " 的" + what + "礼物";
        if (TYPE_AUDIO.equals(type) && durationMs > 0L) {
            label += " · " + durationText();
        }
        return label;
    }

    public String durationText() {
        if (durationMs <= 0L) {
            return "";
        }
        long totalSeconds = Math.max(1L, durationMs / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(java.util.Locale.CHINA, "%d:%02d", minutes, seconds);
    }
}
