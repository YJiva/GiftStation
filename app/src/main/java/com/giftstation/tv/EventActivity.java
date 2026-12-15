package com.giftstation.tv;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 隐藏的宴会设置页：左左右右进入。
 * 设置当前宴会的名称、主题、朋友布置礼物时间、开启祝福时间，并公开二维码。
 * 时间通过专门的日历 + 时间选择器设置。
 */
public class EventActivity extends BaseActivity {
    private static final int REQUEST_START = 201;
    private static final int REQUEST_END = 202;
    private static final int REQUEST_UNLOCK = 203;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<GiftTheme> themes = new ArrayList<>();
    private final List<TextView> themeViews = new ArrayList<>();

    private EditText eventNameInput;
    private TextView prepStartInput;
    private TextView prepEndInput;
    private TextView unlockInput;
    private LinearLayout themeContainer;
    private ImageView qrImage;
    private TextView qrPlaceholder;
    private TextView qrUrl;
    private TextView qrStatus;
    private TextView unlockInfo;
    private TextView manageUrl;
    private TextView eventMessage;
    private String selectedThemeId;

    private long startMillis;
    private long endMillis;
    private long unlockMillis;
    private long loadedEventId;
    private boolean initialFocusRequested;

    private String shownUrl;
    private boolean showingQr;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refreshUi();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_event);

        eventNameInput = findViewById(R.id.eventNameInput);
        prepStartInput = findViewById(R.id.prepStartTime);
        prepEndInput = findViewById(R.id.prepEndTime);
        unlockInput = findViewById(R.id.unlockTime);
        themeContainer = findViewById(R.id.themeContainer);
        qrImage = findViewById(R.id.qrImage);
        qrPlaceholder = findViewById(R.id.qrPlaceholder);
        qrUrl = findViewById(R.id.qrUrl);
        qrStatus = findViewById(R.id.qrStatus);
        unlockInfo = findViewById(R.id.unlockInfo);
        manageUrl = findViewById(R.id.manageUrl);
        eventMessage = findViewById(R.id.eventMessage);

        Banquet active = BanquetStore.getActive();
        if (active == null) {
            eventMessage.setText("当前没有可编辑的宴会");
            finish();
            return;
        }
        loadEventFields(active);

        prepStartInput.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPicker("选择布置开始时间", startMillis, REQUEST_START);
            }
        });
        prepEndInput.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPicker("选择布置截止时间", endMillis, REQUEST_END);
            }
        });
        unlockInput.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPicker("选择礼物开启时间", unlockMillis, REQUEST_UNLOCK);
            }
        });

        findViewById(R.id.btnPublish).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                publishEvent();
            }
        });
        findViewById(R.id.btnCloseQr).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ChannelManager.close();
                hideQr("二维码已关闭\n\n重新开启请再次保存宴会");
                qrStatus.setText("二维码已关闭");
                eventMessage.setText("二维码通道已关闭；已收到的礼物和开启时间会保留");
            }
        });
        findViewById(R.id.btnLocal).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(EventActivity.this, TextBlessingActivity.class));
            }
        });

        View publish = findViewById(R.id.btnPublish);
        publish.requestFocus();
        refreshUi();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !initialFocusRequested) {
            initialFocusRequested = true;
            View publish = findViewById(R.id.btnPublish);
            if (publish != null) {
                publish.requestFocus();
            }
        }
    }

    private void loadEventFields(Banquet active) {
        eventNameInput.setText(active.name);
        selectedThemeId = active.themeId;
        if (!ThemeRegistry.get(selectedThemeId).id().equals(selectedThemeId)) {
            selectedThemeId = ThemeRegistry.defaultThemeId();
        }
        buildThemeChips();

        long now = System.currentTimeMillis();
        long start = active.prepareStart > 0L ? active.prepareStart : now;
        long end = active.prepareEnd > start ? active.prepareEnd
                : start + 2L * 60L * 60L * 1000L;
        long unlock = active.unlockAt > 0L ? active.unlockAt : end;
        setTimeFields(start, end, unlock);
        loadedEventId = active.id;
    }

    private void setTimeFields(long start, long end, long unlock) {
        startMillis = start;
        endMillis = end;
        unlockMillis = unlock;
        setTimeField(prepStartInput, start);
        setTimeField(prepEndInput, end);
        setTimeField(unlockInput, unlock);
    }

    private void setTimeField(TextView field, long millis) {
        field.setText(TimeUtil.format(millis) + "   \u25BE");
    }

    private void openPicker(String title, long initial, int requestCode) {
        hideKeyboard();
        Intent intent = new Intent(this, DateTimePickerActivity.class);
        intent.putExtra(DateTimePickerActivity.EXTRA_INITIAL_MILLIS, initial);
        intent.putExtra(DateTimePickerActivity.EXTRA_TITLE, title);
        startActivityForResult(intent, requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        long millis = data.getLongExtra(DateTimePickerActivity.EXTRA_RESULT_MILLIS, 0L);
        if (millis <= 0L) {
            return;
        }
        if (requestCode == REQUEST_START) {
            startMillis = millis;
            setTimeField(prepStartInput, millis);
        } else if (requestCode == REQUEST_END) {
            endMillis = millis;
            setTimeField(prepEndInput, millis);
        } else if (requestCode == REQUEST_UNLOCK) {
            unlockMillis = millis;
            setTimeField(unlockInput, millis);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Banquet active = BanquetStore.getActive();
        if (active != null && active.id != loadedEventId) {
            loadEventFields(active);
        }
        handler.removeCallbacks(ticker);
        refreshUi();
        handler.postDelayed(ticker, 1000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        hideKeyboard();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        super.onDestroy();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private void buildThemeChips() {
        themes.clear();
        themes.addAll(ThemeRegistry.all());
        themeContainer.removeAllViews();
        themeViews.clear();
        for (GiftTheme theme : themes) {
            final String themeId = theme.id();
            TextView chip = new TextView(this);
            chip.setText(theme.displayName());
            chip.setTextSize(14f);
            chip.setGravity(Gravity.CENTER);
            chip.setTextColor(getColorStateList(R.color.btn_text));
            chip.setPadding((int) dp(16f), (int) dp(8f), (int) dp(16f), (int) dp(8f));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setBackgroundResource(themeId.equals(selectedThemeId)
                    ? R.drawable.bg_button_primary : R.drawable.bg_button);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedThemeId = themeId;
                    updateThemeChips();
                }
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (!themeViews.isEmpty()) {
                params.setMarginStart((int) dp(8f));
            }
            themeContainer.addView(chip, params);
            themeViews.add(chip);
        }
    }

    private void updateThemeChips() {
        for (int i = 0; i < themes.size() && i < themeViews.size(); i++) {
            boolean selected = themes.get(i).id().equals(selectedThemeId);
            themeViews.get(i).setBackgroundResource(
                    selected ? R.drawable.bg_button_primary : R.drawable.bg_button);
        }
    }

    private void publishEvent() {
        hideKeyboard();
        Banquet active = BanquetStore.getActive();
        if (active == null) {
            eventMessage.setText("当前没有可编辑的宴会");
            return;
        }
        String name = eventNameInput.getText().toString().trim();
        if (name.isEmpty()) {
            eventMessage.setText("请先给宴会起一个名字");
            return;
        }
        if (name.length() > 16) {
            name = name.substring(0, 16);
        }
        long start = startMillis;
        long end = endMillis;
        long openAt = unlockMillis;
        long now = System.currentTimeMillis();
        if (start <= 0L || end <= 0L || openAt <= 0L) {
            eventMessage.setText("请通过日历选择器设置完整的时间");
            return;
        }
        if (end <= start) {
            eventMessage.setText("布置截止时间必须晚于布置开始时间");
            return;
        }

        Banquet updated = active.copy();
        updated.name = name;
        updated.themeId = selectedThemeId;
        updated.prepareStart = start;
        updated.prepareEnd = end;
        updated.unlockAt = openAt;
        BanquetStore.update(updated);
        loadedEventId = updated.id;

        if (end <= now) {
            ChannelManager.close();
            hideQr("布置礼物时间已结束\n\n重新设置后可再次开启");
            qrStatus.setText("布置已结束");
            eventMessage.setText("宴会时间已保存；布置礼物时间已结束，二维码未开启");
            refreshUi();
            return;
        }
        if (!ChannelManager.open(this)) {
            ChannelManager.close();
            hideQr("二维码未开启\n\n请检查网络后重试");
            qrStatus.setText("二维码未开启");
            eventMessage.setText("宴会时间已保存，但二维码服务启动失败，请检查网络");
            refreshUi();
            return;
        }
        eventMessage.setText("宴会已保存，二维码已开启，手机扫码就能布置礼物了");
        refreshUi();
    }

    private boolean showQr(String url) {
        if (showingQr && url.equals(shownUrl)) {
            return true;
        }
        Bitmap bitmap = QrCodeUtil.create(url, 720);
        if (bitmap == null) {
            return false;
        }
        qrImage.setImageBitmap(bitmap);
        qrImage.setVisibility(View.VISIBLE);
        qrPlaceholder.setVisibility(View.GONE);
        qrUrl.setText(url);
        shownUrl = url;
        showingQr = true;
        return true;
    }

    private void hideQr(String placeholderText) {
        qrImage.setVisibility(View.GONE);
        qrImage.setImageDrawable(null);
        qrPlaceholder.setVisibility(View.VISIBLE);
        if (placeholderText != null) {
            qrPlaceholder.setText(placeholderText);
        }
        qrUrl.setText("");
        shownUrl = null;
        showingQr = false;
    }

    private void refreshUi() {
        Banquet active = BanquetStore.getActive();
        if (active == null) {
            return;
        }
        if (active.id != loadedEventId) {
            loadEventFields(active);
        }
        long now = System.currentTimeMillis();
        long openAt = active.unlockAt;
        if (openAt <= 0L) {
            unlockInfo.setText("礼物开启时间：尚未设置");
        } else if (now < openAt) {
            unlockInfo.setText("礼物开启时间：" + TimeUtil.formatFriendly(openAt));
        } else {
            unlockInfo.setText("礼物已可开启");
        }
        String adminUrl = AdminServer.getUrl(this);
        manageUrl.setText(adminUrl == null ? "管理页：请先连接网络"
                : "管理页：" + adminUrl);

        if (!ChannelManager.isChannelActive()) {
            if (showingQr) {
                if (active.prepareEnd > 0L && now >= active.prepareEnd) {
                    hideQr("布置礼物时间已结束\n\n重新设置后可再次开启");
                    qrStatus.setText("布置已结束");
                } else {
                    hideQr("二维码未开启\n\n点击右侧\n「保存宴会并公开二维码」");
                    qrStatus.setText("二维码未开启");
                }
            }
            return;
        }
        long end = active.prepareEnd;
        long start = active.prepareStart;
        String url = ChannelManager.getUrl();
        if (url == null) {
            hideQr("未获取到局域网地址\n\n请检查网络后重新保存宴会");
            qrStatus.setText("等待网络连接");
            return;
        }
        if (!showQr(url)) {
            hideQr("二维码生成失败\n\n请重试");
            qrStatus.setText("二维码生成失败");
            return;
        }
        if (now < start) {
            qrStatus.setText("尚未开始布置 · " + TimeUtil.remaining(start - now) + " 后开启");
        } else {
            qrStatus.setText("布置礼物中 · 剩余 " + TimeUtil.remaining(end - now));
        }
    }
}
