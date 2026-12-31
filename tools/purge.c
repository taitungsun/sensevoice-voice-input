/* Android keeps freed memory inside the app; this gives it back to the system (Android 9 and later).
   Build (NDK 28), once per ABI, output in app/src/main/jniLibs/<abi>/libpurge.so:
   clang --target=aarch64-linux-android26 -shared -fPIC -Os -s -o libpurge.so purge.c   (arm64-v8a)
   clang --target=armv7a-linux-androideabi26 ...                                       (armeabi-v7a) */
#include <jni.h>
#include <malloc.h>

#ifndef M_PURGE
#define M_PURGE (-101)
#endif

JNIEXPORT void JNICALL Java_app_dsh_asr_Memory_purge(JNIEnv *env, jobject self) {
    mallopt(M_PURGE, 0);
}
