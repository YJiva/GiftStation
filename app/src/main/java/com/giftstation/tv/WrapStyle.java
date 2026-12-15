package com.giftstation.tv;

/**
 * 一种礼物包装样式。颜色使用 Android ARGB 值，pattern 目前包含
 * plain / dots / stars / stripes / snow，发送端和电视端共用同一份定义。
 */
public final class WrapStyle {
    public final String id;
    public final String name;
    public final int boxColor;
    public final int lidColor;
    public final int ribbonColor;
    public final String pattern;

    public WrapStyle(String id, String name, int boxColor, int lidColor, int ribbonColor, String pattern) {
        this.id = id;
        this.name = name;
        this.boxColor = boxColor;
        this.lidColor = lidColor;
        this.ribbonColor = ribbonColor;
        this.pattern = pattern == null ? "plain" : pattern;
    }

    public String colorHex(int color) {
        return String.format("#%06X", color & 0xFFFFFF);
    }
}
