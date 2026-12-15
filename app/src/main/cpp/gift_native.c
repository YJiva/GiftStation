#include <jni.h>

JNIEXPORT jstring JNICALL
Java_com_giftstation_tv_NativeBridge_nativeSignature(JNIEnv *env, jclass clazz) {
    (void) clazz;
    return (*env)->NewStringUTF(env, "giftstation-native");
}
