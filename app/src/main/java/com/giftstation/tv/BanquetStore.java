package com.giftstation.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 多宴会存储。宴会列表、当前宴会、每个宴会的礼物归属和背景音乐都在这里管理。
 * 旧的单宴会设置（SettingsStore.event_*）会在首次启动本版本时迁移成一场默认宴会。
 */
public final class BanquetStore {
    private static final String PREFS = "gift_banquets";
    private static final Object LOCK = new Object();
    private static final ArrayList<Banquet> ITEMS = new ArrayList<>();
    private static SharedPreferences prefs;
    private static boolean loaded = false;
    private static long version = 0L;

    private BanquetStore() {
    }

    public static void init(Context context) {
        synchronized (LOCK) {
            if (loaded) {
                return;
            }
            prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String json = prefs.getString("items", null);
            if (json != null) {
                try {
                    JSONArray array = new JSONArray(json);
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject object = array.optJSONObject(i);
                        if (object != null) {
                            Banquet banquet = Banquet.fromJson(object);
                            normalize(banquet);
                            ITEMS.add(banquet);
                        }
                    }
                } catch (Exception ignored) {
                    ITEMS.clear();
                }
            }
            if (ITEMS.isEmpty()) {
                // 从 v2 的单宴会设置迁移；新安装时这里也会创建一场默认宴会。
                long now = System.currentTimeMillis();
                Banquet banquet = new Banquet(
                        nextIdLocked(),
                        SettingsStore.getEventName(),
                        ThemeRegistry.get(SettingsStore.getEventTheme()).id(),
                        SettingsStore.getPrepareStart(),
                        SettingsStore.getPrepareEnd(),
                        SettingsStore.getOpenAt(),
                        "",
                        "",
                        now);
                normalize(banquet);
                ITEMS.add(banquet);
                persistLocked();
                SettingsStore.setActiveBanquetId(banquet.id);
                BlessingStore.assignOrphansToEvent(banquet.id);
            }
            sortLocked();
            long activeId = SettingsStore.getActiveBanquetId();
            if (findLocked(activeId) == null) {
                activeId = ITEMS.get(0).id;
                SettingsStore.setActiveBanquetId(activeId);
            }
            if (BlessingStore.assignOrphansToEvent(activeId) > 0) {
                // 已经由 BlessingStore 持久化
            }
            loaded = true;
        }
    }

    private static void normalize(Banquet banquet) {
        if (banquet.name == null || banquet.name.trim().isEmpty()) {
            banquet.name = "圣诞礼物宴会";
        }
        GiftTheme theme = ThemeRegistry.get(banquet.themeId);
        banquet.themeId = theme == null ? ThemeRegistry.defaultThemeId() : theme.id();
        banquet.prepareStart = Math.max(0L, banquet.prepareStart);
        banquet.prepareEnd = Math.max(0L, banquet.prepareEnd);
        banquet.unlockAt = Math.max(0L, banquet.unlockAt);
        banquet.normalizeBgm();
        if (banquet.createdAt <= 0L) {
            banquet.createdAt = banquet.id > 0 ? banquet.id : System.currentTimeMillis();
        }
    }

    private static long nextIdLocked() {
        long max = 0L;
        for (Banquet banquet : ITEMS) {
            max = Math.max(max, banquet.id);
        }
        return Math.max(System.currentTimeMillis(), max + 1L);
    }

    private static void sortLocked() {
        Collections.sort(ITEMS, new Comparator<Banquet>() {
            @Override
            public int compare(Banquet a, Banquet b) {
                int c = Long.compare(a.createdAt, b.createdAt);
                if (c != 0) {
                    return c;
                }
                return Long.compare(a.id, b.id);
            }
        });
    }

    private static Banquet findLocked(long id) {
        for (Banquet banquet : ITEMS) {
            if (banquet.id == id) {
                return banquet;
            }
        }
        return null;
    }

    public static List<Banquet> all() {
        synchronized (LOCK) {
            return new ArrayList<>(ITEMS);
        }
    }

    public static Banquet get(long id) {
        synchronized (LOCK) {
            return findLocked(id);
        }
    }

    public static Banquet getActive() {
        synchronized (LOCK) {
            long activeId = SettingsStore.getActiveBanquetId();
            Banquet active = findLocked(activeId);
            if (active == null && !ITEMS.isEmpty()) {
                active = ITEMS.get(0);
                SettingsStore.setActiveBanquetId(active.id);
            }
            return active;
        }
    }

    public static long version() {
        synchronized (LOCK) {
            return version;
        }
    }

    public static Banquet create(Banquet banquet) {
        synchronized (LOCK) {
            if (banquet.id <= 0L) {
                banquet.id = nextIdLocked();
            }
            if (banquet.createdAt <= 0L) {
                banquet.createdAt = System.currentTimeMillis();
            }
            normalize(banquet);
            ITEMS.add(banquet);
            sortLocked();
            version++;
            persistLocked();
            return banquet;
        }
    }

    public static boolean update(Banquet updated) {
        if (updated == null) {
            return false;
        }
        synchronized (LOCK) {
            for (int i = 0; i < ITEMS.size(); i++) {
                if (ITEMS.get(i).id == updated.id) {
                    normalize(updated);
                    ITEMS.set(i, updated);
                    sortLocked();
                    version++;
                    persistLocked();
                    return true;
                }
            }
            return false;
        }
    }

    public static boolean setActive(long id) {
        synchronized (LOCK) {
            if (findLocked(id) == null) {
                return false;
            }
            if (SettingsStore.getActiveBanquetId() != id) {
                SettingsStore.setActiveBanquetId(id);
                version++;
            }
            return true;
        }
    }

    /**
     * 删除一场宴会及其全部礼物/媒体/自定义背景音乐。
     * 如果删除的是当前宴会，会自动选择另一场；没有其他宴会时创建一场空白默认宴会。
     * 删除当前宴会时还会关闭手机二维码通道。
     */
    public static boolean delete(long id) {
        Banquet removed;
        boolean wasActive;
        synchronized (LOCK) {
            int index = -1;
            for (int i = 0; i < ITEMS.size(); i++) {
                if (ITEMS.get(i).id == id) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                return false;
            }
            removed = ITEMS.remove(index);
            wasActive = SettingsStore.getActiveBanquetId() == id;
            if (wasActive) {
                if (!ITEMS.isEmpty()) {
                    // 回到最近创建的另一场宴会，比跳到最旧的宴会更符合直觉。
                    SettingsStore.setActiveBanquetId(ITEMS.get(ITEMS.size() - 1).id);
                } else {
                    long now = System.currentTimeMillis();
                    Banquet fallback = new Banquet(nextIdLocked(), "圣诞礼物宴会",
                            ThemeRegistry.defaultThemeId(), 0L, 0L, 0L, "", "", now);
                    ITEMS.add(fallback);
                    SettingsStore.setActiveBanquetId(fallback.id);
                }
            }
            version++;
            persistLocked();
        }
        // 可能会触发主线程/服务线程的读写，放到锁外执行。
        BlessingStore.removeByEvent(id);
        cleanupUnusedBgmSource(removed.bgmSource);
        if (wasActive) {
            ChannelManager.close();
        }
        return true;
    }

    /** 管理页切换当前宴会时调用；调用方需先关闭当前二维码通道。 */
    public static boolean activate(long id) {
        synchronized (LOCK) {
            if (findLocked(id) == null) {
                return false;
            }
            SettingsStore.setActiveBanquetId(id);
            version++;
            return true;
        }
    }

    /** 当某个宴会不再引用这个自定义 BGM 时，删除磁盘文件。 */
    public static void cleanupUnusedBgmSource(String source) {
        if (source == null || !source.startsWith("file:")) {
            return;
        }
        boolean stillUsed = false;
        synchronized (LOCK) {
            for (Banquet banquet : ITEMS) {
                if (source.equals(banquet.bgmSource)) {
                    stillUsed = true;
                    break;
                }
            }
        }
        if (!stillUsed) {
            String path = source.substring("file:".length());
            if (!path.isEmpty()) {
                try {
                    new File(path).delete();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static void persistLocked() {
        JSONArray array = new JSONArray();
        for (Banquet banquet : ITEMS) {
            array.put(banquet.toJson());
        }
        if (prefs != null) {
            prefs.edit().putString("items", array.toString()).apply();
        }
    }
}
