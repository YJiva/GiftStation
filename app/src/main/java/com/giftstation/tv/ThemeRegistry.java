package com.giftstation.tv;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ThemeRegistry {
    private static final Map<String, GiftTheme> THEMES = new LinkedHashMap<>();

    static {
        register(new ChristmasGiftTheme());
    }

    private ThemeRegistry() {
    }

    public static synchronized void register(GiftTheme theme) {
        if (theme != null && theme.id() != null) {
            THEMES.put(theme.id(), theme);
        }
    }

    public static synchronized List<GiftTheme> all() {
        return new ArrayList<>(THEMES.values());
    }

    public static synchronized GiftTheme get(String id) {
        GiftTheme theme = id == null ? null : THEMES.get(id);
        if (theme == null) {
            theme = THEMES.values().iterator().next();
        }
        return theme;
    }

    public static synchronized GiftTheme defaultTheme() {
        return THEMES.values().iterator().next();
    }

    public static String defaultThemeId() {
        return defaultTheme().id();
    }
}
