package com.giftstation.tv;

import android.graphics.Canvas;

import java.util.List;

/**
 * 多主题接口。新增节日主题时实现本接口并注册到 {@link ThemeRegistry}，
 * 首页、宴会设置页、二维码页和手机端包装选项都会自动读取该主题。
 */
public interface GiftTheme {
    String id();

    String displayName();

    int backgroundResId();

    List<WrapStyle> wraps();

    String defaultWrapId();

    WrapStyle resolveWrap(String wrapId);

    /** 绘制主题的轻量环境动效（例如飘雪）；可以留空。 */
    void drawAmbient(Canvas canvas, int width, int height, long timeMs);
}
