package com.giftstation.tv;

import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaPlayer.OnCompletionListener;
import android.media.MediaPlayer.OnErrorListener;
import android.media.MediaPlayer.OnPreparedListener;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.VideoView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends BaseActivity {
    /** 从历史宴会列表打开某场宴会时传入；0 表示当前宴会。 */
    public static final String EXTRA_EVENT_ID = "preview_event_id";

    private static final int[] SECRET_EVENT = {
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_RIGHT
    };
    private static final int[] SECRET_HISTORY = {
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_LEFT
    };
    private static final long SECRET_TIMEOUT_MS = 3000L;
    private static final long IMAGE_DURATION_MS = 9000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Handler mediaHandler = new Handler(Looper.getMainLooper());
    private final int[] recentArrows = new int[4];
    private int recentArrowCount;
    private long secretLastTime;

    private ImageView backgroundImage;
    private GiftWallView giftWall;
    private TextView eventNameText;
    private TextView unlockText;
    private TextView channelBadge;
    private TextView emptyText;
    private TextView hintText;
    private TextView banner;
    private FrameLayout lockedOverlay;
    private TextView lockedTitle;
    private TextView lockedDetail;
    private FrameLayout textGiftOverlay;
    private TextView textGiftTitle;
    private TextView textGiftMessage;
    private FrameLayout mediaOverlay;
    private ImageView mediaImage;
    private VideoView mediaVideo;
    private TextView mediaAudio;
    private TextView mediaLabel;

    private Banquet currentEvent;
    private long previewEventId;
    private long seenEventVersion;
    private boolean onboardingRequested;
    private GiftTheme theme;
    private BgmPlayer bgmPlayer;

    private List<Blessing> giftItems = new ArrayList<>();
    private int selectedIndex;
    private boolean itemsInitialized;
    private boolean locked = true;
    private long openAt;
    private boolean destroyed;

    private Blessing currentMedia;
    private MediaPlayer currentAudio;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (destroyed) {
                return;
            }
            syncEventFromStore();
            refreshItems();
            updateUnlockUi(false, false);
            updateChannelBadge();
            updateEmptyState();
            handler.postDelayed(this, 1000L);
        }
    };

    private final Runnable imageTimeout = new Runnable() {
        @Override
        public void run() {
            if (currentMedia != null && Blessing.TYPE_IMAGE.equals(currentMedia.type)) {
                dismissMedia();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        previewEventId = getIntent().getLongExtra(EXTRA_EVENT_ID, 0L);
        bgmPlayer = new BgmPlayer(this);

        backgroundImage = findViewById(R.id.backgroundImage);
        giftWall = findViewById(R.id.giftWall);
        eventNameText = findViewById(R.id.eventNameText);
        unlockText = findViewById(R.id.unlockText);
        channelBadge = findViewById(R.id.channelBadge);
        emptyText = findViewById(R.id.emptyText);
        hintText = findViewById(R.id.hintText);
        banner = findViewById(R.id.banner);
        lockedOverlay = findViewById(R.id.lockedOverlay);
        lockedTitle = findViewById(R.id.lockedTitle);
        lockedDetail = findViewById(R.id.lockedDetail);
        textGiftOverlay = findViewById(R.id.textGiftOverlay);
        textGiftTitle = findViewById(R.id.textGiftTitle);
        textGiftMessage = findViewById(R.id.textGiftMessage);
        mediaOverlay = findViewById(R.id.mediaOverlay);
        mediaImage = findViewById(R.id.mediaImage);
        mediaVideo = findViewById(R.id.mediaVideo);
        mediaAudio = findViewById(R.id.mediaAudio);
        mediaLabel = findViewById(R.id.mediaLabel);

        mediaVideo.setOnPreparedListener(new OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                if (currentMedia != null && Blessing.TYPE_VIDEO.equals(currentMedia.type)) {
                    mediaVideo.start();
                }
            }
        });
        mediaVideo.setOnCompletionListener(new OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                dismissMedia();
            }
        });
        mediaVideo.setOnErrorListener(new OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                showBanner("这段视频无法播放，先收好这份心意吧");
                dismissMedia();
                return true;
            }
        });

        loadEvent(true);
        refreshItems();
        updateUnlockUi(true, true);
        updateChannelBadge();
        updateEmptyState();

        if (!isPreviewMode() && !SettingsStore.isOnboardingShown() && !onboardingRequested) {
            onboardingRequested = true;
            startActivity(new Intent(this, OnboardingActivity.class));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        destroyed = false;
        resetSecret();
        loadEvent(false);
        refreshItems();
        updateUnlockUi(true, true);
        updateChannelBadge();
        updateEmptyState();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        resetSecret();
        dismissMedia();
        if (bgmPlayer != null) {
            bgmPlayer.stop();
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        handler.removeCallbacks(ticker);
        mediaHandler.removeCallbacks(imageTimeout);
        releaseAudio();
        try {
            mediaVideo.stopPlayback();
        } catch (Exception ignored) {
        }
        if (bgmPlayer != null) {
            bgmPlayer.stop();
        }
        super.onDestroy();
    }

    private boolean isPreviewMode() {
        return previewEventId > 0L;
    }

    /**
     * 读取当前要展示的宴会（当前宴会，或历史预览指定的宴会），
     * 刷新主题、背景、名称和背景音乐。
     */
    private void loadEvent(boolean forceResetGifts) {
        Banquet fresh = isPreviewMode() ? BanquetStore.get(previewEventId) : BanquetStore.getActive();
        if (fresh == null) {
            finish();
            return;
        }
        boolean eventChanged = currentEvent == null || currentEvent.id != fresh.id;
        currentEvent = fresh;
        seenEventVersion = BanquetStore.version();
        theme = ThemeRegistry.get(fresh.themeId);
        giftWall.setTheme(theme);
        backgroundImage.setImageResource(theme.backgroundResId());
        eventNameText.setText(fresh.name);

        if (eventChanged || forceResetGifts) {
            hideLockedOverlay();
            hideTextGiftOverlay();
            dismissMedia();
            giftItems = new ArrayList<>();
            itemsInitialized = false;
            selectedIndex = 0;
            giftWall.setItems(giftItems);
        }
        if (bgmPlayer != null) {
            if (isPreviewMode()) {
                bgmPlayer.stop();
            } else {
                bgmPlayer.play(fresh.bgmSource);
            }
        }
    }

    private void syncEventFromStore() {
        if (currentEvent == null) {
            loadEvent(true);
            return;
        }
        boolean changedVersion = BanquetStore.version() != seenEventVersion;
        boolean changedActive = !isPreviewMode()
                && BanquetStore.getActive() != null
                && BanquetStore.getActive().id != currentEvent.id;
        if (changedVersion || changedActive) {
            loadEvent(false);
        }
    }

    private String senderOf(Blessing blessing) {
        if (blessing == null || blessing.sender == null || blessing.sender.trim().isEmpty()) {
            return "匿名朋友";
        }
        return blessing.sender.trim();
    }

    private void refreshItems() {
        if (currentEvent == null) {
            return;
        }
        List<Blessing> latest = BlessingStore.allForEvent(currentEvent.id);
        boolean anyNew = false;
        Blessing newest = null;
        if (itemsInitialized) {
            Set<Long> oldIds = new HashSet<>();
            for (Blessing old : giftItems) {
                oldIds.add(old.id);
            }
            for (Blessing current : latest) {
                if (!oldIds.contains(current.id)) {
                    anyNew = true;
                    if (newest == null || current.time >= newest.time) {
                        newest = current;
                    }
                }
            }
        }
        if (!itemsInitialized || !sameIds(giftItems, latest)) {
            giftItems = latest;
            if (giftItems.isEmpty()) {
                selectedIndex = 0;
            } else if (selectedIndex >= giftItems.size()) {
                selectedIndex = giftItems.size() - 1;
            }
            giftWall.setItems(giftItems);
            giftWall.setSelectedIndex(selectedIndex);
            itemsInitialized = true;
            updateHint();
            if (anyNew && !isPreviewMode()) {
                String who = newest == null ? "" : senderOf(newest);
                showBanner(who.isEmpty()
                        ? "新礼物已放到圣诞树下"
                        : "收到来自 " + who + " 的新礼物");
            }
        }
    }

    private boolean sameIds(List<Blessing> a, List<Blessing> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).id != b.get(i).id) {
                return false;
            }
        }
        return true;
    }

    private void updateHint() {
        if (giftItems.isEmpty()) {
            hintText.setVisibility(View.GONE);
            return;
        }
        hintText.setVisibility(View.VISIBLE);
        int pageCount = (giftItems.size() + GiftWallView.PAGE_SIZE - 1) / GiftWallView.PAGE_SIZE;
        String text = "方向键选择礼物 · 按 OK 打开";
        if (pageCount > 1) {
            int page = selectedIndex / GiftWallView.PAGE_SIZE + 1;
            text += " · 第 " + page + "/" + pageCount + " 页";
        }
        if (isPreviewMode()) {
            text = "历史宴会 · " + text + " · 返回键回列表";
        }
        hintText.setText(text);
    }

    private void updateUnlockUi(boolean force, boolean suppressBanner) {
        if (currentEvent == null) {
            return;
        }
        long now = System.currentTimeMillis();
        openAt = currentEvent.unlockAt;
        boolean shouldLock = openAt <= 0L || now < openAt;
        boolean transitionedToUnlocked = locked && !shouldLock;
        if (locked != shouldLock || force) {
            locked = shouldLock;
            giftWall.setLocked(locked);
            if (!locked && lockedOverlay.getVisibility() == View.VISIBLE) {
                hideLockedOverlay();
            }
            if (transitionedToUnlocked && !suppressBanner && !isPreviewMode()) {
                showBanner("礼物现在可以开启啦！");
            }
        }
        if (openAt <= 0L) {
            unlockText.setText("礼物还没有设置开启时间");
        } else if (now < openAt) {
            unlockText.setText("礼物将于 " + TimeUtil.formatFriendly(openAt)
                    + " 开启 · 还有 " + TimeUtil.remaining(openAt - now));
        } else {
            unlockText.setText("礼物已可开启 · 按 OK 打开");
        }
    }

    private void updateChannelBadge() {
        if (isPreviewMode() || currentEvent == null || !ChannelManager.isChannelActive()) {
            channelBadge.setVisibility(View.GONE);
            return;
        }
        long now = System.currentTimeMillis();
        long start = currentEvent.prepareStart;
        long end = currentEvent.prepareEnd;
        String text;
        if (now < start) {
            text = "布置礼物将在 " + TimeUtil.remaining(start - now) + " 后开始";
        } else {
            text = "布置礼物中 · 剩余 " + TimeUtil.remaining(end - now);
        }
        channelBadge.setText(text);
        channelBadge.setVisibility(View.VISIBLE);
    }

    private void updateEmptyState() {
        boolean empty = giftItems.isEmpty();
        emptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (!empty) {
            return;
        }
        if (isPreviewMode()) {
            emptyText.setText("这场宴会还没有礼物");
            return;
        }
        long now = System.currentTimeMillis();
        if (ChannelManager.isChannelActive() && currentEvent != null) {
            if (now < currentEvent.prepareStart) {
                emptyText.setText("圣诞树下还没有礼物\n礼物布置马上就开始");
            } else {
                emptyText.setText("圣诞树下还没有礼物\n扫描二维码来布置第一份礼物吧");
            }
        } else {
            emptyText.setText("圣诞树下还没有礼物");
        }
    }

    private void showBanner(String text) {
        banner.animate().cancel();
        banner.setText(text);
        banner.setVisibility(View.VISIBLE);
        banner.setAlpha(1f);
        banner.animate().alpha(1f).setStartDelay(2600L).setDuration(100L)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        banner.setVisibility(View.GONE);
                        banner.setAlpha(1f);
                    }
                }).start();
    }

    private void showLockedOverlay() {
        long now = System.currentTimeMillis();
        long target = currentEvent == null ? 0L : currentEvent.unlockAt;
        lockedTitle.setText("还没到时候呐，再等一等吧");
        if (target <= 0L) {
            lockedDetail.setText("宴会开启时间还没有设置");
        } else {
            lockedDetail.setText("礼物将在 " + TimeUtil.formatFriendly(target) + " 开启\n还有 "
                    + TimeUtil.remaining(target - now));
        }
        lockedOverlay.animate().cancel();
        lockedOverlay.setVisibility(View.VISIBLE);
        lockedOverlay.setAlpha(0f);
        lockedOverlay.animate().alpha(1f).setDuration(160L).start();
    }

    private void hideLockedOverlay() {
        lockedOverlay.animate().cancel();
        lockedOverlay.setVisibility(View.GONE);
        lockedOverlay.setAlpha(1f);
    }

    private void showTextGiftOverlay(Blessing blessing) {
        String who = senderOf(blessing);
        String message = blessing.message == null ? "" : blessing.message;
        if (Blessing.TYPE_BOW.equals(blessing.type)
                && (message.isEmpty() || "膜拜".equals(message))) {
            message = "虔诚地膜拜了你，祝福 +1";
        }
        textGiftTitle.setText("来自 " + who + " 的礼物");
        textGiftMessage.setText(message);
        textGiftOverlay.animate().cancel();
        textGiftOverlay.setVisibility(View.VISIBLE);
        textGiftOverlay.setAlpha(0f);
        textGiftOverlay.animate().alpha(1f).setDuration(160L).start();
    }

    private void hideTextGiftOverlay() {
        textGiftOverlay.animate().cancel();
        textGiftOverlay.setVisibility(View.GONE);
        textGiftOverlay.setAlpha(1f);
    }

    private void openSelectedGift() {
        if (giftItems.isEmpty() || selectedIndex < 0 || selectedIndex >= giftItems.size()) {
            showBanner(isPreviewMode() ? "这场宴会还没有礼物" : "圣诞树下还没有礼物");
            return;
        }
        long target = currentEvent == null ? 0L : currentEvent.unlockAt;
        if (target <= 0L || System.currentTimeMillis() < target) {
            showLockedOverlay();
            return;
        }
        Blessing blessing = giftItems.get(selectedIndex);
        if (Blessing.TYPE_TEXT.equals(blessing.type) || Blessing.TYPE_BOW.equals(blessing.type)) {
            showTextGiftOverlay(blessing);
        } else if (Blessing.TYPE_IMAGE.equals(blessing.type)
                || Blessing.TYPE_VIDEO.equals(blessing.type)
                || Blessing.TYPE_AUDIO.equals(blessing.type)) {
            openMedia(blessing);
        }
    }

    private void openMedia(Blessing blessing) {
        currentMedia = blessing;
        mediaLabel.setText(blessing.mediaLabel());
        mediaImage.setVisibility(View.GONE);
        mediaVideo.setVisibility(View.GONE);
        mediaAudio.setVisibility(View.GONE);
        mediaOverlay.animate().cancel();
        mediaOverlay.setVisibility(View.VISIBLE);
        mediaOverlay.setAlpha(0f);
        mediaOverlay.animate().alpha(1f).setDuration(160L).start();
        if (bgmPlayer != null && (Blessing.TYPE_VIDEO.equals(blessing.type)
                || Blessing.TYPE_AUDIO.equals(blessing.type))) {
            bgmPlayer.setDucked(true);
        }

        if (Blessing.TYPE_IMAGE.equals(blessing.type)) {
            Bitmap bitmap = ImageUtils.decodeFile(blessing.filePath, 1920, 1080);
            if (bitmap == null) {
                showBanner("这份图片礼物打不开，先收好这份心意吧");
                dismissMedia();
                return;
            }
            mediaImage.setImageBitmap(bitmap);
            mediaImage.setVisibility(View.VISIBLE);
            mediaHandler.removeCallbacks(imageTimeout);
            mediaHandler.postDelayed(imageTimeout, IMAGE_DURATION_MS);
        } else if (Blessing.TYPE_VIDEO.equals(blessing.type)) {
            mediaVideo.setVisibility(View.VISIBLE);
            try {
                mediaVideo.setVideoPath(blessing.filePath);
            } catch (Exception e) {
                showBanner("这段视频无法播放，先收好这份心意吧");
                dismissMedia();
            }
        } else if (Blessing.TYPE_AUDIO.equals(blessing.type)) {
            mediaAudio.setVisibility(View.VISIBLE);
            startAudio(blessing.filePath);
        }
    }

    private void startAudio(String path) {
        releaseAudio();
        try {
            final MediaPlayer player = new MediaPlayer();
            currentAudio = player;
            player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            player.setDataSource(path);
            player.setOnPreparedListener(new OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    if (mp == currentAudio) {
                        mp.start();
                    }
                }
            });
            player.setOnCompletionListener(new OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    if (mp == currentAudio) {
                        dismissMedia();
                    }
                }
            });
            player.setOnErrorListener(new OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    if (mp == currentAudio) {
                        showBanner("这段语音无法播放，先收好这份心意吧");
                        dismissMedia();
                    }
                    return true;
                }
            });
            player.prepareAsync();
        } catch (Exception e) {
            showBanner("这段语音无法播放，先收好这份心意吧");
            dismissMedia();
        }
    }

    private void releaseAudio() {
        if (currentAudio != null) {
            MediaPlayer player = currentAudio;
            currentAudio = null;
            try {
                if (player.isPlaying()) {
                    player.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                player.release();
            } catch (Exception ignored) {
            }
        }
    }

    private void dismissMedia() {
        mediaHandler.removeCallbacks(imageTimeout);
        releaseAudio();
        try {
            mediaVideo.stopPlayback();
        } catch (Exception ignored) {
        }
        mediaVideo.setVisibility(View.GONE);
        mediaImage.setImageDrawable(null);
        mediaImage.setVisibility(View.GONE);
        mediaAudio.setVisibility(View.GONE);
        mediaOverlay.animate().cancel();
        mediaOverlay.setVisibility(View.GONE);
        mediaOverlay.setAlpha(1f);
        currentMedia = null;
        if (bgmPlayer != null) {
            bgmPlayer.setDucked(false);
        }
    }

    private void navigateHorizontal(int delta) {
        if (giftItems.isEmpty()) {
            return;
        }
        int total = giftItems.size();
        selectedIndex = (selectedIndex + delta + total) % total;
        giftWall.setSelectedIndex(selectedIndex);
        updateHint();
    }

    private void navigateVertical(int direction) {
        if (giftItems.isEmpty()) {
            return;
        }
        int total = giftItems.size();
        int pageStart = (selectedIndex / GiftWallView.PAGE_SIZE) * GiftWallView.PAGE_SIZE;
        int pageCount = Math.min(GiftWallView.PAGE_SIZE, total - pageStart);
        int columns = Math.min(4, pageCount);
        int local = selectedIndex - pageStart;
        int nextLocal = local + direction * columns;
        if (nextLocal >= 0 && nextLocal < pageCount) {
            selectedIndex = pageStart + nextLocal;
            giftWall.setSelectedIndex(selectedIndex);
            updateHint();
        }
    }

    private boolean isConfirmKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_BUTTON_A;
    }

    private void resetSecret() {
        recentArrowCount = 0;
    }

    private void recordArrow(int keyCode) {
        long now = SystemClock.uptimeMillis();
        if (now - secretLastTime > SECRET_TIMEOUT_MS) {
            recentArrowCount = 0;
        }
        secretLastTime = now;
        if (recentArrowCount < 4) {
            recentArrows[recentArrowCount++] = keyCode;
        } else {
            System.arraycopy(recentArrows, 1, recentArrows, 0, 3);
            recentArrows[3] = keyCode;
        }
        if (recentArrowCount == 4) {
            if (matches(recentArrows, SECRET_EVENT)) {
                resetSecret();
                openEventSettings();
            } else if (matches(recentArrows, SECRET_HISTORY)) {
                resetSecret();
                openHistory();
            }
        }
    }

    private boolean matches(int[] actual, int[] expected) {
        if (actual.length != expected.length) {
            return false;
        }
        for (int i = 0; i < actual.length; i++) {
            if (actual[i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private void openEventSettings() {
        resetSecret();
        startActivity(new Intent(this, EventActivity.class));
    }

    private void openHistory() {
        resetSecret();
        startActivity(new Intent(this, HistoryActivity.class));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return super.dispatchKeyEvent(event);
        }
        if (mediaOverlay.getVisibility() == View.VISIBLE) {
            if (isConfirmKey(keyCode) || keyCode == KeyEvent.KEYCODE_BACK) {
                dismissMedia();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (lockedOverlay.getVisibility() == View.VISIBLE) {
            if (isConfirmKey(keyCode) || keyCode == KeyEvent.KEYCODE_BACK) {
                hideLockedOverlay();
                return true;
            }
            if (isArrow(keyCode)) {
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (textGiftOverlay.getVisibility() == View.VISIBLE) {
            if (isConfirmKey(keyCode) || keyCode == KeyEvent.KEYCODE_BACK) {
                hideTextGiftOverlay();
                return true;
            }
            if (isArrow(keyCode)) {
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            navigateHorizontal(-1);
            if (event.getRepeatCount() == 0 && !isPreviewMode()) {
                recordArrow(keyCode);
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            navigateHorizontal(1);
            if (event.getRepeatCount() == 0 && !isPreviewMode()) {
                recordArrow(keyCode);
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            resetSecret();
            navigateVertical(-1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            resetSecret();
            navigateVertical(1);
            return true;
        }
        if (isConfirmKey(keyCode)) {
            resetSecret();
            openSelectedGift();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            resetSecret();
            return super.dispatchKeyEvent(event);
        }
        resetSecret();
        return super.dispatchKeyEvent(event);
    }

    private boolean isArrow(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
    }
}
