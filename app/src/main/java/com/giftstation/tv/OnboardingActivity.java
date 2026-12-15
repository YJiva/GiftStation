package com.giftstation.tv;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/**
 * 首次开屏使用教程。完成后将标记写入 SettingsStore，之后不再显示。
 */
public class OnboardingActivity extends BaseActivity {
    private static final String[] TITLES = {
            "欢迎来到礼物驿站",
            "遥控器怎么玩",
            "朋友用手机送礼物",
            "宴会管理与背景音乐"
    };
    private static final String[] BODIES = {
            "每一份祝福，都会变成圣诞树下的一个礼物盒。\n开启时间之前，所有礼物盒都会上锁；按 OK 只会提示“还没到时候呐，再等一等吧”。\n到开启时间后按 OK，就能拆开里面的文字、图片、视频或语音。",
            "方向键：选择礼物盒 / 翻页\nOK：拆开礼物\n左、左、右、右：当前宴会设置\n右、右、左、左：历史宴会列表\n\n在历史宴会里可以查看过去的礼物，也可以删除整场宴会。",
            "朋友扫码打开手机页，挑选礼物包装后送出礼物。\n\n文字、图片：直接发送。\n视频：直接拍摄，或从相册选择。\n语音：长按圆形按钮录音，松开后自动播放预览，预览结束直接发送；不提供上传。\n\n普通局域网 HTTP 页面中，浏览器禁止网页内录音，语音会打开手机录音机；录完仍会自动预览并发送。",
            "在电脑或手机浏览器打开下面地址，可以增删改查所有宴会、宴会里的礼物和媒体内容。\n还能选择预置圣诞背景音乐，或上传自己的音乐，电视首页会循环播放。\n\n这是开放管理页：同一局域网内知道地址的人都能修改和删除，请仅在可信网络使用。"
    };

    private TextView stepView;
    private TextView titleView;
    private TextView bodyView;
    private TextView extraView;
    private TextView dotsView;
    private TextView skipButton;
    private TextView nextButton;
    private int page;
    private boolean initialFocusRequested;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        stepView = findViewById(R.id.onboardingStep);
        titleView = findViewById(R.id.onboardingTitle);
        bodyView = findViewById(R.id.onboardingBody);
        extraView = findViewById(R.id.onboardingExtra);
        dotsView = findViewById(R.id.onboardingDots);
        skipButton = findViewById(R.id.onboardingSkip);
        nextButton = findViewById(R.id.onboardingNext);

        skipButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishOnboarding();
            }
        });
        nextButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (page < TITLES.length - 1) {
                    page++;
                    renderPage();
                } else {
                    finishOnboarding();
                }
            }
        });
        renderPage();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !initialFocusRequested) {
            initialFocusRequested = true;
            nextButton.requestFocus();
        }
    }

    private void finishOnboarding() {
        SettingsStore.setOnboardingShown(true);
        finish();
    }

    private void renderPage() {
        stepView.setText("首次使用教程 · " + (page + 1) + " / " + TITLES.length);
        titleView.setText(TITLES[page]);
        bodyView.setText(BODIES[page]);
        if (page == TITLES.length - 1) {
            String url = AdminServer.getUrl(this);
            extraView.setVisibility(View.VISIBLE);
            extraView.setText("管理页地址：\n" + (url == null ? "（连接网络后自动生成）" : url));
            skipButton.setVisibility(View.GONE);
        } else {
            extraView.setVisibility(View.GONE);
            skipButton.setVisibility(View.VISIBLE);
        }
        StringBuilder dots = new StringBuilder();
        for (int i = 0; i < TITLES.length; i++) {
            if (i > 0) {
                dots.append("  ");
            }
            dots.append(i == page ? "●" : "○");
        }
        dotsView.setText(dots.toString());
        nextButton.setText(page == TITLES.length - 1 ? "开始使用" : "下一步");
        nextButton.requestFocus();
    }

    @Override
    public void onBackPressed() {
        if (page > 0) {
            page--;
            renderPage();
        } else {
            super.onBackPressed();
        }
    }
}
