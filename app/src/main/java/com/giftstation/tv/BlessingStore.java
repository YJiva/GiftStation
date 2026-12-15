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
import java.util.concurrent.atomic.AtomicLong;

public final class BlessingStore {
    private static final String PREFS = "gift_blessings";
    private static final Object LOCK = new Object();
    private static final ArrayList<Blessing> ITEMS = new ArrayList<>();
    private static final AtomicLong SEQ = new AtomicLong(0L);
    private static final int MAX_ITEMS = 500;
    private static SharedPreferences prefs;
    private static boolean loaded = false;

    private BlessingStore() {
    }

    public static void init(Context context) {
        synchronized (LOCK) {
            if (loaded) {
                return;
            }
            prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String json = prefs.getString("items", null);
            ITEMS.clear();
            if (json != null) {
                try {
                    JSONArray array = new JSONArray(json);
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject object = array.optJSONObject(i);
                        if (object != null) {
                            ITEMS.add(Blessing.fromJson(object));
                        }
                    }
                } catch (Exception ignored) {
                    ITEMS.clear();
                }
            } else {
                // 首次启动时放入几条本地祝福；每个 Blessing 都会在首页变成一个礼物盒
                long now = System.currentTimeMillis();
                ITEMS.add(new Blessing(now - 7200000L, Blessing.TYPE_TEXT, "礼物驿站",
                        "圣诞快乐，平安喜乐", null, now - 7200000L, "classic", 0L));
                ITEMS.add(new Blessing(now - 3600000L, Blessing.TYPE_TEXT, "礼物驿站",
                        "愿所有美好，如期而至", null, now - 3600000L, "forest", 0L));
                ITEMS.add(new Blessing(now - 1800000L, Blessing.TYPE_TEXT, "礼物驿站",
                        "把星星装进口袋，把祝福送给你", null, now - 1800000L, "snow", 0L));
                persistLocked();
            }
            Collections.sort(ITEMS, new Comparator<Blessing>() {
                @Override
                public int compare(Blessing a, Blessing b) {
                    return Long.compare(a.time, b.time);
                }
            });
            loaded = true;
        }
    }

    public static long nextId() {
        long base = System.currentTimeMillis() * 1000L;
        long seq = SEQ.incrementAndGet() % 1000L;
        return base + seq;
    }

    public static Blessing addNew(String type, String sender, String message, String filePath) {
        return addNew(type, sender, message, filePath, null, 0L);
    }

    public static Blessing addNew(String type, String sender, String message, String filePath,
                                  String wrapId, long durationMs) {
        return addNew(0L, type, sender, message, filePath, wrapId, durationMs);
    }

    public static Blessing addNew(long eventId, String type, String sender, String message,
                                  String filePath, String wrapId, long durationMs) {
        Blessing blessing = new Blessing(nextId(), type, sender, message, filePath,
                System.currentTimeMillis(), wrapId, durationMs, eventId);
        return add(blessing);
    }

    public static Blessing add(Blessing blessing) {
        synchronized (LOCK) {
            ITEMS.add(blessing);
            if (ITEMS.size() > MAX_ITEMS) {
                // 太多时移除最旧的非媒体文本，避免无限增长
                for (int i = 0; i < ITEMS.size() && ITEMS.size() > MAX_ITEMS; i++) {
                    Blessing old = ITEMS.get(i);
                    if (old.filePath == null) {
                        ITEMS.remove(i);
                        i--;
                    }
                }
            }
            Collections.sort(ITEMS, new Comparator<Blessing>() {
                @Override
                public int compare(Blessing a, Blessing b) {
                    return Long.compare(a.time, b.time);
                }
            });
            persistLocked();
            return blessing;
        }
    }

    public static List<Blessing> all() {
        synchronized (LOCK) {
            return new ArrayList<>(ITEMS);
        }
    }

    public static List<Blessing> allForEvent(long eventId) {
        synchronized (LOCK) {
            List<Blessing> result = new ArrayList<>();
            for (Blessing blessing : ITEMS) {
                if (blessing.eventId == eventId) {
                    result.add(blessing);
                }
            }
            return result;
        }
    }

    public static List<Blessing> since(long timestamp) {
        synchronized (LOCK) {
            List<Blessing> result = new ArrayList<>();
            for (Blessing blessing : ITEMS) {
                if (blessing.time > timestamp) {
                    result.add(blessing);
                }
            }
            return result;
        }
    }

    public static int count() {
        synchronized (LOCK) {
            return ITEMS.size();
        }
    }

    public static int countForEvent(long eventId) {
        synchronized (LOCK) {
            int count = 0;
            for (Blessing blessing : ITEMS) {
                if (blessing.eventId == eventId) {
                    count++;
                }
            }
            return count;
        }
    }

    public static int countTypeForEvent(long eventId, String type) {
        synchronized (LOCK) {
            int count = 0;
            for (Blessing blessing : ITEMS) {
                if (blessing.eventId == eventId && type != null && type.equals(blessing.type)) {
                    count++;
                }
            }
            return count;
        }
    }

    public static Blessing find(long id) {
        synchronized (LOCK) {
            for (Blessing blessing : ITEMS) {
                if (blessing.id == id) {
                    return blessing;
                }
            }
            return null;
        }
    }

    /** 管理端更新礼物元数据/内容时调用；媒体文件替换由调用者处理。 */
    public static boolean update(Blessing updated) {
        if (updated == null) {
            return false;
        }
        synchronized (LOCK) {
            for (int i = 0; i < ITEMS.size(); i++) {
                if (ITEMS.get(i).id == updated.id) {
                    ITEMS.set(i, updated);
                    Collections.sort(ITEMS, new Comparator<Blessing>() {
                        @Override
                        public int compare(Blessing a, Blessing b) {
                            return Long.compare(a.time, b.time);
                        }
                    });
                    persistLocked();
                    return true;
                }
            }
            return false;
        }
    }

    /** 删除一场宴会拥有的全部礼物和媒体文件。 */
    public static int removeByEvent(long eventId) {
        synchronized (LOCK) {
            int removed = 0;
            for (int i = 0; i < ITEMS.size(); i++) {
                Blessing blessing = ITEMS.get(i);
                if (blessing.eventId == eventId) {
                    ITEMS.remove(i);
                    deleteFile(blessing.filePath);
                    removed++;
                    i--;
                }
            }
            if (removed > 0) {
                persistLocked();
            }
            return removed;
        }
    }

    /** 把旧版本里没有 eventId 的礼物归到指定宴会。 */
    public static int assignOrphansToEvent(long eventId) {
        synchronized (LOCK) {
            int changed = 0;
            for (Blessing blessing : ITEMS) {
                if (blessing.eventId <= 0L) {
                    blessing.eventId = eventId;
                    changed++;
                }
            }
            if (changed > 0) {
                persistLocked();
            }
            return changed;
        }
    }

    public static boolean remove(long id) {
        synchronized (LOCK) {
            for (int i = 0; i < ITEMS.size(); i++) {
                if (ITEMS.get(i).id == id) {
                    Blessing removed = ITEMS.remove(i);
                    deleteFile(removed.filePath);
                    persistLocked();
                    return true;
                }
            }
            return false;
        }
    }

    private static void persistLocked() {
        JSONArray array = new JSONArray();
        for (Blessing blessing : ITEMS) {
            array.put(blessing.toJson());
        }
        if (prefs != null) {
            prefs.edit().putString("items", array.toString()).apply();
        }
    }

    private static void deleteFile(String path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        try {
            new File(path).delete();
        } catch (Exception ignored) {
        }
    }
}
