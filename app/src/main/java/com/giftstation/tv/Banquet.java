package com.giftstation.tv;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 一场宴会：宴会名称、主题、朋友布置礼物的窗口、礼物开启时间、循环背景音乐。
 * 每一场宴会都保存为独立记录，礼物通过 eventId 归属于宴会。
 */
public class Banquet {
    public long id;
    public String name;
    public String themeId;
    public long prepareStart;
    public long prepareEnd;
    public long unlockAt;
    /** "" 表示无背景音乐；"preset:<id>" 表示预置；"file:<path>" 表示上传的音乐。 */
    public String bgmSource;
    /** 背景音乐显示名称（原始文件名或预置名称）。 */
    public String bgmName;
    public long createdAt;

    public Banquet() {
    }

    public Banquet(long id, String name, String themeId, long prepareStart, long prepareEnd,
                   long unlockAt, String bgmSource, String bgmName, long createdAt) {
        this.id = id;
        this.name = name;
        this.themeId = themeId;
        this.prepareStart = prepareStart;
        this.prepareEnd = prepareEnd;
        this.unlockAt = unlockAt;
        this.bgmSource = bgmSource == null ? "" : bgmSource;
        this.bgmName = bgmName == null ? "" : bgmName;
        this.createdAt = createdAt;
    }

    public Banquet copy() {
        return new Banquet(id, name, themeId, prepareStart, prepareEnd, unlockAt,
                bgmSource, bgmName, createdAt);
    }

    public JSONObject toJson() {
        JSONObject object = new JSONObject();
        try {
            object.put("id", id);
            object.put("name", name == null ? "" : name);
            object.put("themeId", themeId == null ? "" : themeId);
            object.put("prepareStart", prepareStart);
            object.put("prepareEnd", prepareEnd);
            object.put("unlockAt", unlockAt);
            object.put("bgmSource", bgmSource == null ? "" : bgmSource);
            object.put("bgmName", bgmName == null ? "" : bgmName);
            object.put("createdAt", createdAt);
        } catch (JSONException e) {
            throw new RuntimeException(e);
        }
        return object;
    }

    public static Banquet fromJson(JSONObject object) {
        Banquet banquet = new Banquet();
        banquet.id = object.optLong("id");
        banquet.name = object.optString("name", "圣诞礼物宴会");
        banquet.themeId = object.optString("themeId", ThemeRegistry.defaultThemeId());
        banquet.prepareStart = object.optLong("prepareStart", 0L);
        banquet.prepareEnd = object.optLong("prepareEnd", 0L);
        banquet.unlockAt = object.optLong("unlockAt", 0L);
        banquet.bgmSource = object.optString("bgmSource", "");
        banquet.bgmName = object.optString("bgmName", "");
        banquet.createdAt = object.optLong("createdAt", banquet.id > 0 ? banquet.id : System.currentTimeMillis());
        return banquet;
    }

    /** 当预置编号不存在或为空时，确保 source/name 一致。 */
    public void normalizeBgm() {
        if (bgmSource == null || bgmSource.isEmpty()) {
            bgmSource = "";
            bgmName = "";
            return;
        }
        if (bgmSource.startsWith("preset:")) {
            String presetId = bgmSource.substring("preset:".length());
            String presetName = MusicPresets.nameFor(presetId);
            if (presetName == null) {
                bgmSource = "";
                bgmName = "";
            } else if (bgmName == null || bgmName.isEmpty()) {
                bgmName = presetName;
            }
        } else if (bgmSource.startsWith("file:")) {
            if (bgmName == null) {
                bgmName = "";
            }
        } else {
            bgmSource = "";
            bgmName = "";
        }
    }
}
