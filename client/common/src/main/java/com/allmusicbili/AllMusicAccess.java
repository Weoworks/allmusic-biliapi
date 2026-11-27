package com.allmusicbili;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Reflection bridge to AllMusic's client classes. Keeping this reflective
 * means the companion mod compiles without an AllMusic jar and tolerates
 * AllMusic versions that only differ in method bodies.
 */
public final class AllMusicAccess {
    private static final String CORE = "com.coloryr.allmusic.client.core.AllMusicCore";
    private static final String PLAYER = "com.coloryr.allmusic.client.core.AllMusicPlayer";
    private static final String HUD = "com.coloryr.allmusic.client.core.AllMusicHud";

    private static Class<?> coreClass;
    private static Field playerField;
    private static Field hudField;
    private static Method setMusic;
    private static Method setTime;
    private static Method hudSetTime;
    private static Method hudSetLyric;
    private static Method hudSetInfo;
    private static Method hudSetImg;
    private static Method hudClear;
    private static Field nowTaskField;
    private static Field taskTimeField;

    private AllMusicAccess() {
    }

    private static synchronized boolean init() {
        if (coreClass != null) return true;
        try {
            ClassLoader loader = AllMusicAccess.class.getClassLoader();
            coreClass = Class.forName(CORE, false, loader);
            playerField = coreClass.getDeclaredField("player");
            playerField.setAccessible(true);
            hudField = coreClass.getDeclaredField("hud");
            hudField.setAccessible(true);

            Class<?> playerClass = Class.forName(PLAYER, false, loader);
            setMusic = playerClass.getMethod("setMusic", String.class);
            setTime = playerClass.getMethod("setTime", int.class);
            nowTaskField = playerClass.getDeclaredField("nowTask");
            nowTaskField.setAccessible(true);

            Class<?> taskClass = Class.forName("com.coloryr.allmusic.client.core.objs.PlayTaskObj", false, loader);
            taskTimeField = taskClass.getField("time");

            Class<?> hudClass = Class.forName(HUD, false, loader);
            hudSetTime = hudClass.getMethod("setTime", long.class, long.class);
            hudSetLyric = hudClass.getMethod("setLyric", String.class, String.class, String.class);
            hudSetInfo = hudClass.getMethod("setInfo", String.class);
            hudSetImg = hudClass.getMethod("setImg", String.class);
            hudClear = hudClass.getMethod("clear");
            return true;
        } catch (Throwable e) {
            System.err.println("[allmusic-bili] AllMusic reflection unavailable: " + e);
            return false;
        }
    }

    public static Object player() {
        if (!init()) return null;
        try {
            return playerField.get(null);
        } catch (Throwable e) {
            return null;
        }
    }

    public static Object hud() {
        if (!init()) return null;
        try {
            return hudField.get(null);
        } catch (Throwable e) {
            return null;
        }
    }

    public static void setMusic(Object player, String url) {
        if (player == null || url == null || !init()) return;
        try {
            setMusic.invoke(player, url);
        } catch (Throwable e) {
            System.err.println("[allmusic-bili] setMusic failed: " + e);
        }
    }

    public static void setTime(Object player, int ms) {
        if (player == null || !init()) return;
        try {
            setTime.invoke(player, Math.max(0, ms));
        } catch (Throwable e) {
            System.err.println("[allmusic-bili] setTime failed: " + e);
        }
    }

    public static boolean hasTask(Object player) {
        if (player == null || !init()) return false;
        try {
            return nowTaskField.get(player) != null;
        } catch (Throwable e) {
            return false;
        }
    }

    public static int positionMs(Object player) {
        if (player == null || !init()) return -1;
        try {
            Object task = nowTaskField.get(player);
            if (task == null) return -1;
            return taskTimeField.getInt(task);
        } catch (Throwable e) {
            return -1;
        }
    }

    public static void hudTime(long totalMs, long nowMs) {
        Object hud = hud();
        if (hud == null || !init()) return;
        try {
            hudSetTime.invoke(hud, totalMs, nowMs);
        } catch (Throwable ignored) {
        }
    }

    public static void hudLyric(String text) {
        Object hud = hud();
        if (hud == null || !init()) return;
        try {
            hudSetLyric.invoke(hud, text == null ? "" : text, "", "");
        } catch (Throwable ignored) {
        }
    }

    public static void hudInfo(String text) {
        Object hud = hud();
        if (hud == null || !init()) return;
        try {
            hudSetInfo.invoke(hud, text == null ? "" : text);
        } catch (Throwable ignored) {
        }
    }

    public static void hudImg(String url) {
        Object hud = hud();
        if (hud == null || !init() || url == null || url.isEmpty()) return;
        try {
            hudSetImg.invoke(hud, url);
        } catch (Throwable ignored) {
        }
    }

    public static void hudClear() {
        Object hud = hud();
        if (hud == null || !init()) return;
        try {
            hudClear.invoke(hud);
        } catch (Throwable ignored) {
        }
    }
}
