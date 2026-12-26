/*
 * Royal Launcher — Native OpenJDK + JNI Execution Engine (GPL-3.0)
 * Copyright (C) 2026 Royal Launcher contributors
 *
 * Loads OpenJDK `libjvm.so` dynamically via `dlopen`, spawns the JVM on a
 * dedicated worker thread, redirects stdout/stderr into Kotlin log callbacks,
 * binds the live Android Surface (ANativeWindow), and forwards LWJGL/GLFW
 * keyboard/mouse/touch events into `libglfw.so`.
 */

#include "royal_native.h"

#include <android/native_window_jni.h>
#include <dlfcn.h>
#include <errno.h>
#include <jni.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

typedef jint (*JNI_CreateJavaVM_fn)(JavaVM** pvm, void** penv, void* args);

typedef struct RoyalJvmLaunchParams {
    char* java_home;
    char* libjvm_path;
    char* main_class;
    char* game_dir;
    char** jvm_args;
    int jvm_arg_count;
    char** app_args;
    int app_arg_count;
} RoyalJvmLaunchParams;

static JavaVM* g_android_vm = NULL;
static jclass g_bridge_class = NULL;
static jmethodID g_on_log_method = NULL;
static jmethodID g_on_exit_method = NULL;

static atomic_bool g_jvm_running = false;
static atomic_bool g_log_pipe_running = false;
static int g_log_pipe_fd[2] = {-1, -1};
static pthread_t g_log_thread;
static pthread_t g_jvm_thread;
static char g_active_renderer[64] = "opengles2";

static void emit_java_log(const char* line) {
    if (!line || !line[0]) return;
    RLOGI("[MC] %s", line);
    if (!g_android_vm || !g_bridge_class || !g_on_log_method) return;

    JNIEnv* env = NULL;
    bool attached = false;
    jint st = (*g_android_vm)->GetEnv(g_android_vm, (void**)&env, JNI_VERSION_1_6);
    if (st == JNI_EDETACHED) {
        if ((*g_android_vm)->AttachCurrentThread(g_android_vm, &env, NULL) != JNI_OK) return;
        attached = true;
    } else if (st != JNI_OK || !env) {
        return;
    }

    jstring jline = (*env)->NewStringUTF(env, line);
    if (jline) {
        (*env)->CallStaticVoidMethod(env, g_bridge_class, g_on_log_method, jline);
        (*env)->DeleteLocalRef(env, jline);
    }
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
    }
    if (attached) {
        (*g_android_vm)->DetachCurrentThread(g_android_vm);
    }
}

static void emit_java_exit(jint exit_code) {
    if (!g_android_vm || !g_bridge_class || !g_on_exit_method) return;
    JNIEnv* env = NULL;
    bool attached = false;
    if ((*g_android_vm)->GetEnv(g_android_vm, (void**)&env, JNI_VERSION_1_6) == JNI_EDETACHED) {
        if ((*g_android_vm)->AttachCurrentThread(g_android_vm, &env, NULL) != JNI_OK) return;
        attached = true;
    }
    if (env) {
        (*env)->CallStaticVoidMethod(env, g_bridge_class, g_on_exit_method, exit_code);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
        }
    }
    if (attached) {
        (*g_android_vm)->DetachCurrentThread(g_android_vm);
    }
}

static void* log_reader_thread(void* arg) {
    char buf[1024];
    while (atomic_load(&g_log_pipe_running)) {
        ssize_t n = read(g_log_pipe_fd[0], buf, sizeof(buf) - 1);
        if (n <= 0) {
            if (n < 0 && errno == EINTR) continue;
            break;
        }
        buf[n] = '\0';
        char* saveptr = NULL;
        char* line = strtok_r(buf, "\r\n", &saveptr);
        while (line) {
            emit_java_log(line);
            line = strtok_r(NULL, "\r\n", &saveptr);
        }
    }
    return NULL;
}

static void ensure_stdio_pipe(void) {
    if (atomic_load(&g_log_pipe_running)) return;
    if (pipe(g_log_pipe_fd) != 0) return;
    setvbuf(stdout, NULL, _IOLBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);
    dup2(g_log_pipe_fd[1], STDOUT_FILENO);
    dup2(g_log_pipe_fd[1], STDERR_FILENO);
    atomic_store(&g_log_pipe_running, true);
    pthread_create(&g_log_thread, NULL, log_reader_thread, NULL);
}

static void free_launch_params(RoyalJvmLaunchParams* p) {
    if (!p) return;
    free(p->java_home);
    free(p->libjvm_path);
    free(p->main_class);
    free(p->game_dir);
    for (int i = 0; i < p->jvm_arg_count; i++) free(p->jvm_args[i]);
    free(p->jvm_args);
    for (int i = 0; i < p->app_arg_count; i++) free(p->app_args[i]);
    free(p->app_args);
    free(p);
}

static char* dup_jstring(JNIEnv* env, jstring s) {
    if (!s) return strdup("");
    const char* utf = (*env)->GetStringUTFChars(env, s, NULL);
    char* copy = utf ? strdup(utf) : strdup("");
    if (utf) (*env)->ReleaseStringUTFChars(env, s, utf);
    return copy;
}

static void* jvm_worker_thread(void* raw_params) {
    RoyalJvmLaunchParams* p = (RoyalJvmLaunchParams*)raw_params;
    int exit_code = 0;

    if (p->game_dir && p->game_dir[0]) {
        if (chdir(p->game_dir) != 0) {
            RLOGW("chdir(%s) failed: %s", p->game_dir, strerror(errno));
        }
    }

    if (p->java_home && p->java_home[0]) {
        setenv("JAVA_HOME", p->java_home, 1);
    }
    setenv("POJAV_RENDERER", g_active_renderer, 1);
    setenv("LIBGL_ES", "2", 1);

    emit_java_log("Loading OpenJDK runtime...");
    void* jvm_handle = dlopen(p->libjvm_path, RTLD_GLOBAL | RTLD_NOW);
    if (!jvm_handle) {
        char msg[512];
        snprintf(msg, sizeof(msg), "Failed to dlopen libjvm.so: %s", dlerror());
        emit_java_log(msg);
        exit_code = -10;
        goto cleanup;
    }

    JNI_CreateJavaVM_fn create_vm = (JNI_CreateJavaVM_fn)dlsym(jvm_handle, "JNI_CreateJavaVM");
    if (!create_vm) {
        emit_java_log("JNI_CreateJavaVM symbol not found in libjvm.so");
        exit_code = -11;
        goto cleanup;
    }

    JavaVMOption* options = (JavaVMOption*)calloc((size_t)(p->jvm_arg_count + 1), sizeof(JavaVMOption));
    if (!options) {
        emit_java_log("Out of memory allocating JVM options");
        exit_code = -12;
        goto cleanup;
    }
    for (int i = 0; i < p->jvm_arg_count; i++) {
        options[i].optionString = p->jvm_args[i];
    }

    JavaVMInitArgs vm_args;
    memset(&vm_args, 0, sizeof(vm_args));
    vm_args.version = JNI_VERSION_1_8;
    vm_args.nOptions = p->jvm_arg_count;
    vm_args.options = options;
    vm_args.ignoreUnrecognized = JNI_TRUE;

    JavaVM* mc_vm = NULL;
    JNIEnv* mc_env = NULL;
    emit_java_log("Creating Java VM...");
    jint res = create_vm(&mc_vm, (void**)&mc_env, &vm_args);
    free(options);

    if (res != JNI_OK || !mc_vm || !mc_env) {
        char msg[128];
        snprintf(msg, sizeof(msg), "JNI_CreateJavaVM failed with code %d", (int)res);
        emit_java_log(msg);
        exit_code = -13;
        goto cleanup;
    }

    // Convert dotted class name to slash format
    char* slash_class = strdup(p->main_class);
    for (char* c = slash_class; *c; c++) {
        if (*c == '.') *c = '/';
    }

    jclass main_cls = (*mc_env)->FindClass(mc_env, slash_class);
    free(slash_class);
    if (!main_cls) {
        if ((*mc_env)->ExceptionCheck(mc_env)) {
            (*mc_env)->ExceptionDescribe(mc_env);
            (*mc_env)->ExceptionClear(mc_env);
        }
        emit_java_log("Main class not found on classpath.");
        exit_code = -14;
        goto destroy_vm;
    }

    jmethodID main_mid = (*mc_env)->GetStaticMethodID(mc_env, main_cls, "main", "([Ljava/lang/String;)V");
    if (!main_mid) {
        emit_java_log("Static main(String[]) not found.");
        exit_code = -15;
        goto destroy_vm;
    }

    jclass str_cls = (*mc_env)->FindClass(mc_env, "java/lang/String");
    jobjectArray app_arr = (*mc_env)->NewObjectArray(mc_env, p->app_arg_count, str_cls, NULL);
    for (int i = 0; i < p->app_arg_count; i++) {
        jstring s = (*mc_env)->NewStringUTF(mc_env, p->app_args[i]);
        (*mc_env)->SetObjectArrayElement(mc_env, app_arr, i, s);
        (*mc_env)->DeleteLocalRef(mc_env, s);
    }

    emit_java_log("Invoking Minecraft main()...");
    (*mc_env)->CallStaticVoidMethod(mc_env, main_cls, main_mid, app_arr);
    if ((*mc_env)->ExceptionCheck(mc_env)) {
        (*mc_env)->ExceptionDescribe(mc_env);
        (*mc_env)->ExceptionClear(mc_env);
        emit_java_log("Minecraft terminated with an uncaught exception.");
        exit_code = -20;
    }

destroy_vm:
    (*mc_vm)->DestroyJavaVM(mc_vm);

cleanup:
    atomic_store(&g_jvm_running, false);
    emit_java_exit(exit_code);
    free_launch_params(p);
    return NULL;
}

/* --- JNI_OnLoad & Bridge Bindings --- */

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* reserved) {
    g_android_vm = vm;
    JNIEnv* env = NULL;
    if ((*vm)->GetEnv(vm, (void**)&env, JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }
    jclass local_cls = (*env)->FindClass(env, "com/example/data/runtime/RoyalNativeBridge");
    if (local_cls) {
        g_bridge_class = (jclass)(*env)->NewGlobalRef(env, local_cls);
        g_on_log_method = (*env)->GetStaticMethodID(env, g_bridge_class, "onNativeLog", "(Ljava/lang/String;)V");
        g_on_exit_method = (*env)->GetStaticMethodID(env, g_bridge_class, "onNativeExit", "(I)V");
        (*env)->DeleteLocalRef(env, local_cls);
    } else if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
    }
    RLOGI("Royal Launcher libpojavexec.so loaded (arm64-v8a)");
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeAttachSurface(
    JNIEnv* env, jclass clazz, jobject surface, jint width, jint height) {
    if (!surface) {
        royal_glfw_clear_native_window();
        return;
    }
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (!window) {
        RLOGE("ANativeWindow_fromSurface returned NULL");
        return;
    }
    royal_glfw_set_native_window(window, (int)width, (int)height);
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeDetachSurface(JNIEnv* env, jclass clazz) {
    royal_glfw_clear_native_window();
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSetRenderer(
    JNIEnv* env, jclass clazz, jstring renderer_code) {
    char* code = dup_jstring(env, renderer_code);
    strncpy(g_active_renderer, code, sizeof(g_active_renderer) - 1);
    g_active_renderer[sizeof(g_active_renderer) - 1] = '\0';
    royal_glfw_set_renderer_code(g_active_renderer);
    free(code);
}

JNIEXPORT jint JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeLaunchJvm(
    JNIEnv* env,
    jclass clazz,
    jstring java_home,
    jstring libjvm_path,
    jobjectArray jvm_args,
    jstring main_class,
    jobjectArray app_args,
    jstring game_dir) {
    if (atomic_exchange(&g_jvm_running, true)) {
        return -1; /* Already running */
    }
    ensure_stdio_pipe();

    RoyalJvmLaunchParams* p = (RoyalJvmLaunchParams*)calloc(1, sizeof(RoyalJvmLaunchParams));
    if (!p) {
        atomic_store(&g_jvm_running, false);
        return -2;
    }
    p->java_home = dup_jstring(env, java_home);
    p->libjvm_path = dup_jstring(env, libjvm_path);
    p->main_class = dup_jstring(env, main_class);
    p->game_dir = dup_jstring(env, game_dir);

    p->jvm_arg_count = jvm_args ? (*env)->GetArrayLength(env, jvm_args) : 0;
    p->jvm_args = (char**)calloc((size_t)(p->jvm_arg_count + 1), sizeof(char*));
    for (int i = 0; i < p->jvm_arg_count; i++) {
        jstring s = (jstring)(*env)->GetObjectArrayElement(env, jvm_args, i);
        p->jvm_args[i] = dup_jstring(env, s);
        if (s) (*env)->DeleteLocalRef(env, s);
    }

    p->app_arg_count = app_args ? (*env)->GetArrayLength(env, app_args) : 0;
    p->app_args = (char**)calloc((size_t)(p->app_arg_count + 1), sizeof(char*));
    for (int i = 0; i < p->app_arg_count; i++) {
        jstring s = (jstring)(*env)->GetObjectArrayElement(env, app_args, i);
        p->app_args[i] = dup_jstring(env, s);
        if (s) (*env)->DeleteLocalRef(env, s);
    }

    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);
    pthread_attr_setstacksize(&attr, 8 * 1024 * 1024);

    if (pthread_create(&g_jvm_thread, &attr, jvm_worker_thread, p) != 0) {
        pthread_attr_destroy(&attr);
        free_launch_params(p);
        atomic_store(&g_jvm_running, false);
        return -3;
    }
    pthread_attr_destroy(&attr);
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeRequestExit(JNIEnv* env, jclass clazz) {
    royal_glfw_request_close();
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSendKeyEvent(
    JNIEnv* env, jclass clazz, jint glfw_key, jint scancode, jint action, jint mods) {
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_KEY;
    evt.a = glfw_key;
    evt.b = scancode;
    evt.c = action;
    evt.d = mods;
    royal_glfw_push_event(&evt);
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSendMouseButton(
    JNIEnv* env, jclass clazz, jint button, jint action, jint mods) {
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_MOUSE_BUTTON;
    evt.a = button;
    evt.b = action;
    evt.c = mods;
    royal_glfw_push_event(&evt);
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSendCursorPos(
    JNIEnv* env, jclass clazz, jdouble x, jdouble y) {
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_CURSOR_POS;
    evt.x = x;
    evt.y = y;
    royal_glfw_push_event(&evt);
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSendCursorDelta(
    JNIEnv* env, jclass clazz, jdouble dx, jdouble dy) {
    royal_glfw_apply_cursor_delta((double)dx, (double)dy);
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSendScroll(
    JNIEnv* env, jclass clazz, jdouble x_offset, jdouble y_offset) {
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_SCROLL;
    evt.x = x_offset;
    evt.y = y_offset;
    royal_glfw_push_event(&evt);
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSendChar(
    JNIEnv* env, jclass clazz, jint codepoint) {
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_CHAR;
    evt.a = codepoint;
    royal_glfw_push_event(&evt);
}

JNIEXPORT void JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeSetCursorGrabbed(
    JNIEnv* env, jclass clazz, jboolean grabbed) {
    royal_glfw_set_cursor_grabbed(grabbed == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeIsRunning(JNIEnv* env, jclass clazz) {
    return atomic_load(&g_jvm_running) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_example_data_runtime_RoyalNativeBridge_nativeGetEngineInfo(JNIEnv* env, jclass clazz) {
    int w = 0, h = 0;
    royal_glfw_get_window_size(&w, &h);
    char info[256];
    snprintf(info, sizeof(info),
             "RoyalNative arm64-v8a | renderer=%s | surface=%dx%d | running=%s",
             g_active_renderer, w, h, atomic_load(&g_jvm_running) ? "true" : "false");
    return (*env)->NewStringUTF(env, info);
}
