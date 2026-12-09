#include <jni.h>

/*
 * A tiny JNI marker library. Its only purpose is to make the APK's native
 * ABI explicit. Gradle filters this target to arm64-v8a only.
 */
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void) vm;
    (void) reserved;
    return JNI_VERSION_1_6;
}
