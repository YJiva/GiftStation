package com.giftstation.tv;

import java.util.ArrayList;
import java.util.List;

/** 内置的循环背景音乐。音频文件位于 res/raw。 */
public final class MusicPresets {
    public static final class Preset {
        public final String id;
        public final String name;
        public final int resId;

        Preset(String id, String name, int resId) {
            this.id = id;
            this.name = name;
            this.resId = resId;
        }
    }

    private static final List<Preset> PRESETS = new ArrayList<>();

    static {
        PRESETS.add(new Preset("jingle_bells", "铃儿响叮当", R.raw.jingle_bells));
        PRESETS.add(new Preset("silent_night", "平安夜", R.raw.silent_night));
        PRESETS.add(new Preset("we_wish_you", "我们祝你圣诞快乐", R.raw.we_wish_you));
    }

    private MusicPresets() {
    }

    public static List<Preset> all() {
        return new ArrayList<>(PRESETS);
    }

    public static Preset find(String id) {
        if (id == null) {
            return null;
        }
        for (Preset preset : PRESETS) {
            if (preset.id.equals(id)) {
                return preset;
            }
        }
        return null;
    }

    public static String nameFor(String id) {
        Preset preset = find(id);
        return preset == null ? null : preset.name;
    }

    /** 返回 "preset:<id>" 中预置的名称，找不到返回 null。 */
    public static String presetNameOfSource(String source) {
        if (source == null || !source.startsWith("preset:")) {
            return null;
        }
        return nameFor(source.substring("preset:".length()));
    }
}
