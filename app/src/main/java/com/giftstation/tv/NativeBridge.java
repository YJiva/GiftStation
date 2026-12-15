package com.giftstation.tv;

/**
 * 极小的 JNI 桥接：每个 ABI 分包中带一个对应架构的 libgiftstation.so。
 * 即使原生库意外缺失，应用本身的所有功能仍然可用。
 */
public final class NativeBridge {
    private static boolean tried = false;
    private static boolean loaded = false;

    private NativeBridge() {
    }

    public static String signature() {
        synchronized (NativeBridge.class) {
            if (!tried) {
                tried = true;
                try {
                    System.loadLibrary("giftstation");
                    loaded = true;
                } catch (Throwable ignored) {
                    loaded = false;
                }
            }
            if (!loaded) {
                return "unavailable";
            }
            try {
                return nativeSignature();
            } catch (Throwable ignored) {
                return "unavailable";
            }
        }
    }

    private static native String nativeSignature();
}
