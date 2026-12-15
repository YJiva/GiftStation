package com.giftstation.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * 首页的礼物盒墙：每个本地祝福对应一个礼物盒，布局为每页最多 8 个（4 列 × 2 行）。
 * 礼物盒的包装样式由 {@link GiftTheme} 提供，因此后续新增节日主题不需要改这个 View。
 */
public class GiftWallView extends View {
    public static final int PAGE_SIZE = 8;
    private static final int COLUMNS = 4;

    private final List<Blessing> items = new ArrayList<>();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final RectF patternRect = new RectF();

    private GiftTheme theme;
    private int selectedIndex;
    private boolean locked = true;
    private float density = 1f;

    public GiftWallView(Context context) {
        super(context);
        init();
    }

    public GiftWallView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public GiftWallView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setWillNotDraw(false);
        density = getResources().getDisplayMetrics().density;
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    private float dp(float value) {
        return value * density;
    }

    public void setTheme(GiftTheme newTheme) {
        theme = newTheme;
        invalidate();
    }

    public void setItems(List<Blessing> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        if (items.isEmpty()) {
            selectedIndex = 0;
        } else if (selectedIndex >= items.size()) {
            selectedIndex = items.size() - 1;
        }
        invalidate();
    }

    public void setSelectedIndex(int index) {
        if (index < 0) {
            index = 0;
        }
        if (!items.isEmpty() && index >= items.size()) {
            index = items.size() - 1;
        }
        if (selectedIndex != index) {
            selectedIndex = index;
            invalidate();
        }
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public void setLocked(boolean value) {
        if (locked != value) {
            locked = value;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (theme == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        theme.drawAmbient(canvas, getWidth(), getHeight(), now);
        if (!items.isEmpty()) {
            drawPage(canvas, now);
        }
        if (isAttachedToWindow()) {
            // 约 30fps 足够表现飘雪和选中呼吸光效，同时给低配电视留出余量
            postInvalidateDelayed(33L);
        }
    }

    private void drawPage(Canvas canvas, long now) {
        int total = items.size();
        int safeSelected = Math.max(0, Math.min(selectedIndex, total - 1));
        int page = safeSelected / PAGE_SIZE;
        int pageStart = page * PAGE_SIZE;
        int pageCount = Math.min(PAGE_SIZE, total - pageStart);
        int cols = Math.min(COLUMNS, pageCount);
        int rows = (pageCount + cols - 1) / cols;

        float width = getWidth();
        float height = getHeight();
        float topInset = dp(118f);
        float bottomInset = dp(72f);
        float sideInset = dp(24f);
        float availableWidth = width - 2f * sideInset;
        float cellWidth = availableWidth / cols;
        float cellHeight = (height - topInset - bottomInset) / rows;

        for (int local = 0; local < pageCount; local++) {
            int global = pageStart + local;
            int row = local / cols;
            int col = local % cols;
            int rowCount = Math.min(cols, pageCount - row * cols);
            float rowStartX = (width - rowCount * cellWidth) / 2f;
            float cx = rowStartX + col * cellWidth + cellWidth / 2f;
            float cy = topInset + cellHeight * (row + 0.5f);
            float boxWidth = Math.min(cellWidth * 0.66f, dp(154f));
            float maxByHeight = (cellHeight - dp(38f)) / 0.78f;
            boxWidth = Math.max(dp(64f), Math.min(boxWidth, maxByHeight));
            boolean selected = global == safeSelected;
            if (selected) {
                boxWidth *= 1.05f;
            }
            drawGift(canvas, items.get(global), cx, cy, boxWidth, selected, now);
        }
    }

    private void drawGift(Canvas canvas, Blessing blessing, float cx, float cy,
                          float boxWidth, boolean selected, long now) {
        float boxHeight = boxWidth * 0.78f;
        float tagGap = dp(10f);
        float tagHeight = dp(22f);
        float totalHeight = boxHeight + tagGap + tagHeight;
        float topY = cy - totalHeight / 2f;
        WrapStyle style = theme.resolveWrap(blessing.wrapId);

        if (selected) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(now / 1000f * 3.2f);
            rect.set(cx - boxWidth * 0.58f - dp(16f), topY - dp(12f),
                    cx + boxWidth * 0.58f + dp(16f), topY + boxHeight + tagGap + tagHeight + dp(8f));
            fillPaint.setColor(0xFFFFD27A);
            fillPaint.setAlpha(20 + (int) (20 * pulse));
            canvas.drawRoundRect(rect, dp(22f), dp(22f), fillPaint);
            strokePaint.setColor(0xFFFFD27A);
            strokePaint.setAlpha(150 + (int) (85 * pulse));
            strokePaint.setStrokeWidth(dp(2.2f));
            canvas.drawRoundRect(rect, dp(22f), dp(22f), strokePaint);
        }

        // 礼物盒在地面的投影
        fillPaint.setColor(0xFF000000);
        fillPaint.setAlpha(95);
        rect.set(cx - boxWidth * 0.50f, topY + boxHeight * 0.91f,
                cx + boxWidth * 0.50f, topY + boxHeight * 1.07f);
        canvas.drawOval(rect, fillPaint);

        float bodyLeft = cx - boxWidth * 0.46f;
        float bodyRight = cx + boxWidth * 0.46f;
        float bodyTop = topY + boxHeight * 0.36f;
        float bodyBottom = topY + boxHeight;
        float lidLeft = cx - boxWidth * 0.52f;
        float lidRight = cx + boxWidth * 0.52f;
        float lidTop = topY + boxHeight * 0.18f;
        float lidBottom = topY + boxHeight * 0.43f;

        // 盒身
        fillPaint.setColor(style.boxColor);
        fillPaint.setAlpha(255);
        rect.set(bodyLeft, bodyTop, bodyRight, bodyBottom);
        canvas.drawRoundRect(rect, dp(4f), dp(4f), fillPaint);
        drawPattern(canvas, rect, dp(4f), style.pattern, style, false);

        // 盒身横向与纵向丝带
        fillPaint.setColor(style.ribbonColor);
        fillPaint.setAlpha(255);
        float bandCenter = bodyTop + (bodyBottom - bodyTop) * 0.36f;
        float bandHalf = boxHeight * 0.065f;
        rect.set(bodyLeft, bandCenter - bandHalf, bodyRight, bandCenter + bandHalf);
        canvas.drawRect(rect, fillPaint);
        rect.set(cx - boxWidth * 0.075f, bodyTop, cx + boxWidth * 0.075f, bodyBottom);
        canvas.drawRect(rect, fillPaint);

        // 盒盖
        fillPaint.setColor(style.lidColor);
        fillPaint.setAlpha(255);
        rect.set(lidLeft, lidTop, lidRight, lidBottom);
        canvas.drawRoundRect(rect, dp(5f), dp(5f), fillPaint);
        patternRect.set(lidLeft, lidTop, lidRight, lidBottom);
        drawPattern(canvas, patternRect, dp(5f), style.pattern, style, true);

        // 盒盖上的纵向丝带
        fillPaint.setColor(style.ribbonColor);
        fillPaint.setAlpha(255);
        rect.set(cx - boxWidth * 0.075f, lidTop, cx + boxWidth * 0.075f, lidBottom);
        canvas.drawRect(rect, fillPaint);

        drawBow(canvas, cx, lidTop, boxWidth, style);

        // 柔和的高光
        fillPaint.setColor(0x30FFFFFF);
        fillPaint.setAlpha(0x30);
        rect.set(bodyLeft + dp(5f), bodyTop + dp(6f), bodyLeft + boxWidth * 0.16f, bodyBottom - dp(10f));
        canvas.drawRoundRect(rect, dp(3f), dp(3f), fillPaint);

        if (locked) {
            // 锁定时略微盖一层暗色，再画小锁徽标
            fillPaint.setColor(0x55000000);
            fillPaint.setAlpha(0x55);
            rect.set(lidLeft, topY + boxHeight * 0.10f, lidRight, bodyBottom);
            canvas.drawRoundRect(rect, dp(6f), dp(6f), fillPaint);
            drawLockBadge(canvas, cx + boxWidth * 0.40f, topY + boxHeight * 0.12f, dp(11f));
        } else if (selected) {
            drawSparkle(canvas, cx + boxWidth * 0.42f, topY + boxHeight * 0.10f, dp(7f));
        }

        drawTag(canvas, blessing.sender, cx, topY + boxHeight + tagGap, tagHeight, boxWidth);
    }

    private void drawPattern(Canvas canvas, RectF area, float corner, String pattern,
                             WrapStyle style, boolean lid) {
        if (pattern == null || "plain".equals(pattern)) {
            return;
        }
        clipPath.reset();
        clipPath.addRoundRect(area, corner, corner, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);
        int color = "snow".equals(pattern) ? 0xFFFFFFFF : style.ribbonColor;
        int alpha = lid ? 52 : 72;
        if ("stripes".equals(pattern)) {
            strokePaint.setColor(color);
            strokePaint.setAlpha(alpha + 25);
            strokePaint.setStrokeWidth(dp(2.2f));
            float step = dp(15f);
            for (float x = area.left - area.height(); x < area.right + area.height(); x += step) {
                canvas.drawLine(x, area.bottom, x + area.height(), area.top, strokePaint);
            }
        } else if ("stars".equals(pattern)) {
            fillPaint.setColor(color);
            fillPaint.setAlpha(alpha + 25);
            float step = dp(23f);
            int row = 0;
            for (float y = area.top + dp(8f); y < area.bottom + step; y += step) {
                float offset = (row % 2 == 0) ? 0f : step * 0.5f;
                for (float x = area.left + dp(7f) + offset; x < area.right + step; x += step) {
                    drawSmallStar(canvas, x, y, dp(2.4f));
                }
                row++;
            }
        } else {
            fillPaint.setColor(color);
            fillPaint.setAlpha(alpha);
            float step = dp(15f);
            int row = 0;
            for (float y = area.top + dp(7f); y < area.bottom + step; y += step) {
                float offset = (row % 2 == 0) ? 0f : step * 0.5f;
                for (float x = area.left + dp(7f) + offset; x < area.right + step; x += step) {
                    canvas.drawCircle(x, y, dp(1.5f), fillPaint);
                }
                row++;
            }
        }
        canvas.restore();
    }

    private void drawBow(Canvas canvas, float cx, float lidTop, float boxWidth, WrapStyle style) {
        float knotY = lidTop - boxWidth * 0.035f;
        float loopWidth = boxWidth * 0.22f;
        float loopHeight = boxWidth * 0.15f;
        fillPaint.setColor(style.ribbonColor);
        fillPaint.setAlpha(255);

        canvas.save();
        canvas.rotate(-18f, cx, knotY);
        rect.set(cx - loopWidth - dp(2f), knotY - loopHeight, cx - dp(1f), knotY + loopHeight * 0.65f);
        canvas.drawOval(rect, fillPaint);
        canvas.restore();
        canvas.save();
        canvas.rotate(18f, cx, knotY);
        rect.set(cx + dp(1f), knotY - loopHeight, cx + loopWidth + dp(2f), knotY + loopHeight * 0.65f);
        canvas.drawOval(rect, fillPaint);
        canvas.restore();

        path.reset();
        path.moveTo(cx - dp(2f), knotY);
        path.lineTo(cx - boxWidth * 0.16f, knotY + boxWidth * 0.17f);
        path.lineTo(cx - boxWidth * 0.07f, knotY + boxWidth * 0.19f);
        path.close();
        canvas.drawPath(path, fillPaint);
        path.reset();
        path.moveTo(cx + dp(2f), knotY);
        path.lineTo(cx + boxWidth * 0.16f, knotY + boxWidth * 0.17f);
        path.lineTo(cx + boxWidth * 0.07f, knotY + boxWidth * 0.19f);
        path.close();
        canvas.drawPath(path, fillPaint);

        canvas.drawCircle(cx, knotY, boxWidth * 0.055f, fillPaint);
        fillPaint.setColor(0x40FFFFFF);
        fillPaint.setAlpha(0x40);
        canvas.drawCircle(cx - loopWidth * 0.45f, knotY - loopHeight * 0.35f, boxWidth * 0.06f, fillPaint);
    }

    private void drawLockBadge(Canvas canvas, float cx, float cy, float radius) {
        fillPaint.setColor(0xCC1B1B1B);
        fillPaint.setAlpha(0xCC);
        canvas.drawCircle(cx, cy, radius, fillPaint);
        strokePaint.setColor(0xCCFFD27A);
        strokePaint.setAlpha(0xCC);
        strokePaint.setStrokeWidth(dp(1.5f));
        canvas.drawCircle(cx, cy, radius, strokePaint);

        // 锁体
        fillPaint.setColor(0xFFFFFFFF);
        fillPaint.setAlpha(255);
        rect.set(cx - radius * 0.32f, cy - radius * 0.10f, cx + radius * 0.32f, cy + radius * 0.46f);
        canvas.drawRoundRect(rect, radius * 0.12f, radius * 0.12f, fillPaint);
        // 锁梁
        strokePaint.setColor(0xFFFFFFFF);
        strokePaint.setAlpha(255);
        strokePaint.setStrokeWidth(Math.max(dp(1.4f), radius * 0.16f));
        rect.set(cx - radius * 0.26f, cy - radius * 0.50f, cx + radius * 0.26f, cy - radius * 0.02f);
        canvas.drawArc(rect, 180f, 180f, false, strokePaint);
        // 锁孔
        fillPaint.setColor(0xCC1B1B1B);
        fillPaint.setAlpha(0xCC);
        canvas.drawCircle(cx, cy + radius * 0.16f, radius * 0.10f, fillPaint);
    }

    private void drawSparkle(Canvas canvas, float x, float y, float radius) {
        path.reset();
        path.moveTo(x, y - radius);
        path.lineTo(x + radius * 0.25f, y - radius * 0.25f);
        path.lineTo(x + radius, y);
        path.lineTo(x + radius * 0.25f, y + radius * 0.25f);
        path.lineTo(x, y + radius);
        path.lineTo(x - radius * 0.25f, y + radius * 0.25f);
        path.lineTo(x - radius, y);
        path.lineTo(x - radius * 0.25f, y - radius * 0.25f);
        path.close();
        fillPaint.setColor(0xFFFFE6A8);
        fillPaint.setAlpha(235);
        canvas.drawPath(path, fillPaint);
    }

    private void drawSmallStar(Canvas canvas, float x, float y, float radius) {
        path.reset();
        path.moveTo(x, y - radius);
        path.lineTo(x + radius * 0.28f, y - radius * 0.28f);
        path.lineTo(x + radius, y);
        path.lineTo(x + radius * 0.28f, y + radius * 0.28f);
        path.lineTo(x, y + radius);
        path.lineTo(x - radius * 0.28f, y + radius * 0.28f);
        path.lineTo(x - radius, y);
        path.lineTo(x - radius * 0.28f, y - radius * 0.28f);
        path.close();
        canvas.drawPath(path, fillPaint);
    }

    private void drawTag(Canvas canvas, String sender, float cx, float top, float tagHeight,
                         float boxWidth) {
        String who = sender == null || sender.trim().isEmpty() ? "匿名朋友" : sender.trim();
        String label = "来自 " + who;
        textPaint.setTextSize(dp(12.5f));
        float maxTextWidth = Math.min(dp(150f), boxWidth * 1.15f);
        label = ellipsize(label, textPaint, maxTextWidth);
        float textWidth = textPaint.measureText(label);
        float tagWidth = Math.min(dp(164f), textWidth + dp(20f));
        rect.set(cx - tagWidth / 2f, top, cx + tagWidth / 2f, top + tagHeight);
        fillPaint.setColor(0xB3000000);
        fillPaint.setAlpha(0xB3);
        canvas.drawRoundRect(rect, tagHeight / 2f, tagHeight / 2f, fillPaint);
        textPaint.setColor(0xFFFFFFFF);
        textPaint.setAlpha(240);
        float baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f;
        canvas.drawText(label, cx, baseline, textPaint);
    }

    private String ellipsize(String text, Paint paint, float maxWidth) {
        if (paint.measureText(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        while (text.length() > 1 && paint.measureText(text + ellipsis) > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return text + ellipsis;
    }
}
