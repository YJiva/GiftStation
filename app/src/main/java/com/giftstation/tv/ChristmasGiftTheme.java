package com.giftstation.tv;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class ChristmasGiftTheme implements GiftTheme {
    private static final int SNOW_COUNT = 42;
    private final List<WrapStyle> wraps;
    private final float[] snowX = new float[SNOW_COUNT];
    private final float[] snowY = new float[SNOW_COUNT];
    private final float[] snowSpeed = new float[SNOW_COUNT];
    private final float[] snowRadius = new float[SNOW_COUNT];
    private final float[] snowPhase = new float[SNOW_COUNT];
    private final Paint snowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ChristmasGiftTheme() {
        List<WrapStyle> list = new ArrayList<>();
        // 发送端的包装选项来自这里；以后新增主题时，各自维护自己的包装集合即可。
        list.add(new WrapStyle("classic", "经典红金", 0xFFC62828, 0xFFE53935, 0xFFFFD54F, "dots"));
        list.add(new WrapStyle("forest", "松林绿", 0xFF1B5E20, 0xFF2E7D32, 0xFFFFD54F, "stars"));
        list.add(new WrapStyle("snow", "初雪", 0xFFCFD8DC, 0xFFECEFF1, 0xFFD32F2F, "plain"));
        list.add(new WrapStyle("midnight", "午夜蓝", 0xFF1A237E, 0xFF283593, 0xFFB0BEC5, "stars"));
        list.add(new WrapStyle("berry", "莓果粉", 0xFFAD1457, 0xFFD81B60, 0xFFFFF3E0, "stripes"));
        wraps = Collections.unmodifiableList(list);

        Random random = new Random(20261225L);
        for (int i = 0; i < SNOW_COUNT; i++) {
            snowX[i] = random.nextFloat();
            snowY[i] = random.nextFloat();
            snowSpeed[i] = 0.008f + random.nextFloat() * 0.018f;
            snowRadius[i] = 1.0f + random.nextFloat() * 2.2f;
            snowPhase[i] = random.nextFloat() * 6.2831855f;
        }
    }

    @Override
    public String id() {
        return "christmas";
    }

    @Override
    public String displayName() {
        return "圣诞";
    }

    @Override
    public int backgroundResId() {
        return R.drawable.bg_christmas;
    }

    @Override
    public List<WrapStyle> wraps() {
        return wraps;
    }

    @Override
    public String defaultWrapId() {
        return "classic";
    }

    @Override
    public WrapStyle resolveWrap(String wrapId) {
        if (wrapId != null) {
            for (WrapStyle style : wraps) {
                if (style.id.equals(wrapId)) {
                    return style;
                }
            }
        }
        return wraps.get(0);
    }

    @Override
    public void drawAmbient(Canvas canvas, int width, int height, long timeMs) {
        float densityScale = Math.max(1f, width / 960f);
        float time = timeMs / 1000f;
        for (int i = 0; i < SNOW_COUNT; i++) {
            float x = snowX[i] * width + (float) Math.sin(time * 0.35f + snowPhase[i]) * 14f * densityScale;
            float travel = (snowY[i] + time * snowSpeed[i]) % 1.1f;
            float y = travel * (height + 30f * densityScale) - 15f * densityScale;
            snowPaint.setColor(0xFFFFFFFF);
            snowPaint.setAlpha(38 + (int) (34 * (0.5f + 0.5f * Math.sin(time * 0.8f + snowPhase[i]))));
            canvas.drawCircle(x, y, snowRadius[i] * densityScale, snowPaint);
        }
    }
}
