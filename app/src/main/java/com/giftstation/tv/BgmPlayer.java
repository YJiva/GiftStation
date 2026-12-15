package com.giftstation.tv;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;

import java.io.File;

/** 电视首页循环背景音乐播放器。 */
public final class BgmPlayer {
    private final Context context;
    private MediaPlayer player;
    private String source = "";
    private boolean ducked;
    private boolean released;

    public BgmPlayer(Context context) {
        this.context = context.getApplicationContext();
    }

    /** 尝试循环播放一个 BGM；相同来源不会重新开始。 */
    public synchronized void play(String bgmSource) {
        String wanted = bgmSource == null ? "" : bgmSource;
        if (wanted.equals(source) && player != null) {
            applyVolume();
            return;
        }
        stopInternal();
        released = false;
        source = wanted;
        if (wanted.isEmpty()) {
            return;
        }
        try {
            if (wanted.startsWith("preset:")) {
                String id = wanted.substring("preset:".length());
                MusicPresets.Preset preset = MusicPresets.find(id);
                if (preset == null) {
                    source = "";
                    return;
                }
                MediaPlayer presetPlayer = MediaPlayer.create(context, preset.resId);
                if (presetPlayer == null) {
                    source = "";
                    return;
                }
                player = presetPlayer;
                player.setLooping(true);
                player.setAudioStreamType(AudioManager.STREAM_MUSIC);
                applyVolume();
                player.start();
            } else if (wanted.startsWith("file:")) {
                String path = wanted.substring("file:".length());
                File file = new File(path);
                if (!file.exists()) {
                    source = "";
                    return;
                }
                final MediaPlayer mediaPlayer = new MediaPlayer();
                player = mediaPlayer;
                mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
                mediaPlayer.setLooping(true);
                mediaPlayer.setDataSource(path);
                mediaPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                    @Override
                    public void onPrepared(MediaPlayer mp) {
                        if (mp == player && !released) {
                            applyVolume();
                            try {
                                mp.start();
                            } catch (Exception ignored) {
                            }
                        }
                    }
                });
                mediaPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                    @Override
                    public boolean onError(MediaPlayer mp, int what, int extra) {
                        if (mp == player) {
                            stopInternal();
                            source = "";
                        }
                        return true;
                    }
                });
                mediaPlayer.prepareAsync();
            } else {
                source = "";
            }
        } catch (Exception e) {
            stopInternal();
            source = "";
        }
    }

    public synchronized void stop() {
        released = true;
        stopInternal();
    }

    public synchronized String currentSource() {
        return source;
    }

    public synchronized void setDucked(boolean duck) {
        ducked = duck;
        applyVolume();
    }

    private void applyVolume() {
        if (player == null) {
            return;
        }
        float volume = ducked ? 0.12f : 0.55f;
        try {
            player.setVolume(volume, volume);
        } catch (Exception ignored) {
        }
    }

    private void stopInternal() {
        if (player != null) {
            MediaPlayer old = player;
            player = null;
            try {
                if (old.isPlaying()) {
                    old.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                old.release();
            } catch (Exception ignored) {
            }
        }
        source = "";
    }
}
