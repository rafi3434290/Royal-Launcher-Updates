/*
 * Royal Launcher — LWJGL3-compatible GLFW 3.3 Android Shim (GPL-3.0)
 * Copyright (C) 2026 Royal Launcher contributors
 *
 * Exports standard GLFW 3.3 symbols backed by ANativeWindow + EGL and an
 * atomic/mutex-guarded input event queue fed from libpojavexec.so.
 */

#include "royal_native.h"

#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#define GLFW_TRUE 1
#define GLFW_FALSE 0
#define GLFW_CURSOR 0x00033001
#define GLFW_CURSOR_NORMAL 0x00034001
#define GLFW_CURSOR_HIDDEN 0x00034002
#define GLFW_CURSOR_DISABLED 0x00034003

typedef struct GLFWwindow GLFWwindow;
typedef struct GLFWmonitor GLFWmonitor;

typedef struct GLFWvidmode {
    int width;
    int height;
    int redBits;
    int greenBits;
    int blueBits;
    int refreshRate;
} GLFWvidmode;

typedef void (*GLFWerrorfun)(int error_code, const char* description);
typedef void (*GLFWkeyfun)(GLFWwindow* window, int key, int scancode, int action, int mods);
typedef void (*GLFWcharfun)(GLFWwindow* window, unsigned int codepoint);
typedef void (*GLFWcursorposfun)(GLFWwindow* window, double xpos, double ypos);
typedef void (*GLFWmousebuttonfun)(GLFWwindow* window, int button, int action, int mods);
typedef void (*GLFWscrollfun)(GLFWwindow* window, double xoffset, double yoffset);
typedef void (*GLFWframebuffersizefun)(GLFWwindow* window, int width, int height);
typedef void (*GLFWwindowsizefun)(GLFWwindow* window, int width, int height);
typedef void (*GLFWwindowclosefun)(GLFWwindow* window);

struct GLFWwindow {
    int width;
    int height;
    int should_close;
    void* user_ptr;
    EGLDisplay display;
    EGLSurface surface;
    EGLContext context;
    EGLConfig config;
    int swap_interval;
    GLFWkeyfun key_cb;
    GLFWcharfun char_cb;
    GLFWcursorposfun cursor_pos_cb;
    GLFWmousebuttonfun mouse_btn_cb;
    GLFWscrollfun scroll_cb;
    GLFWframebuffersizefun fb_size_cb;
    GLFWwindowsizefun win_size_cb;
    GLFWwindowclosefun close_cb;
};

static pthread_mutex_t g_state_mutex = PTHREAD_MUTEX_INITIALIZER;
static ANativeWindow* g_native_window = NULL;
static int g_window_width = 1280;
static int g_window_height = 720;
static char g_renderer_code[64] = "opengles2";
static bool g_cursor_grabbed = false;
static double g_cursor_x = 640.0;
static double g_cursor_y = 360.0;
static struct GLFWwindow* g_current_window = NULL;
static GLFWerrorfun g_error_cb = NULL;
static uint64_t g_start_time_ns = 0;
static GLFWvidmode g_vidmode = {1280, 720, 8, 8, 8, 60};
static int g_dummy_monitor = 1;

static RoyalInputEvent g_event_queue[ROYAL_EVENT_QUEUE_SIZE];
static size_t g_queue_head = 0;
static size_t g_queue_tail = 0;

static uint64_t now_monotonic_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000000ULL + (uint64_t)ts.tv_nsec;
}

static bool init_egl_for_window_locked(struct GLFWwindow* win) {
    if (!g_native_window) {
        RLOGW("init_egl_for_window_locked: ANativeWindow not yet attached");
        return false;
    }

    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (display == EGL_NO_DISPLAY) {
        RLOGE("eglGetDisplay failed");
        return false;
    }
    EGLint major = 0, minor = 0;
    if (!eglInitialize(display, &major, &minor)) {
        RLOGE("eglInitialize failed: 0x%x", eglGetError());
        return false;
    }

    const EGLint config_attribs[] = {
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, 24,
        EGL_STENCIL_SIZE, 8,
        EGL_NONE
    };
    EGLConfig config = NULL;
    EGLint num_configs = 0;
    if (!eglChooseConfig(display, config_attribs, &config, 1, &num_configs) || num_configs < 1) {
        RLOGE("eglChooseConfig failed: 0x%x", eglGetError());
        return false;
    }

    EGLint format = 0;
    eglGetConfigAttrib(display, config, EGL_NATIVE_VISUAL_ID, &format);
    ANativeWindow_setBuffersGeometry(g_native_window, g_window_width, g_window_height, format);

    EGLSurface surface = eglCreateWindowSurface(display, config, g_native_window, NULL);
    if (surface == EGL_NO_SURFACE) {
        RLOGE("eglCreateWindowSurface failed: 0x%x", eglGetError());
        return false;
    }

    const EGLint ctx_attribs[] = {
        EGL_CONTEXT_CLIENT_VERSION, 3,
        EGL_NONE
    };
    EGLContext context = eglCreateContext(display, config, EGL_NO_CONTEXT, ctx_attribs);
    if (context == EGL_NO_CONTEXT) {
        const EGLint fallback_ctx[] = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE};
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, fallback_ctx);
    }
    if (context == EGL_NO_CONTEXT) {
        RLOGE("eglCreateContext failed: 0x%x", eglGetError());
        eglDestroySurface(display, surface);
        return false;
    }

    win->display = display;
    win->config = config;
    win->surface = surface;
    win->context = context;
    RLOGI("EGL %d.%d context ready (%dx%d, renderer=%s)",
          major, minor, g_window_width, g_window_height, g_renderer_code);
    return true;
}

static void destroy_egl_surface_locked(struct GLFWwindow* win) {
    if (!win || win->display == EGL_NO_DISPLAY) return;
    eglMakeCurrent(win->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (win->surface != EGL_NO_SURFACE) {
        eglDestroySurface(win->display, win->surface);
        win->surface = EGL_NO_SURFACE;
    }
}

/* --- Internal bridge entry points used by libpojavexec.so --- */

void royal_glfw_set_native_window(ANativeWindow* window, int width, int height) {
    pthread_mutex_lock(&g_state_mutex);
    if (g_native_window && g_native_window != window) {
        if (g_current_window) {
            destroy_egl_surface_locked(g_current_window);
        }
        ANativeWindow_release(g_native_window);
    }
    g_native_window = window;
    if (width > 0) {
        g_window_width = width;
        g_vidmode.width = width;
    }
    if (height > 0) {
        g_window_height = height;
        g_vidmode.height = height;
    }
    if (g_current_window) {
        g_current_window->width = g_window_width;
        g_current_window->height = g_window_height;
        if (g_current_window->display == EGL_NO_DISPLAY && g_native_window) {
            init_egl_for_window_locked(g_current_window);
        } else if (g_native_window && g_current_window->surface == EGL_NO_SURFACE) {
            g_current_window->surface = eglCreateWindowSurface(
                g_current_window->display, g_current_window->config, g_native_window, NULL);
        }
    }
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_RESIZE;
    evt.a = g_window_width;
    evt.b = g_window_height;
    size_t next = (g_queue_tail + 1) % ROYAL_EVENT_QUEUE_SIZE;
    if (next != g_queue_head) {
        g_event_queue[g_queue_tail] = evt;
        g_queue_tail = next;
    }
    pthread_mutex_unlock(&g_state_mutex);
}

void royal_glfw_clear_native_window(void) {
    pthread_mutex_lock(&g_state_mutex);
    if (g_current_window) {
        destroy_egl_surface_locked(g_current_window);
    }
    if (g_native_window) {
        ANativeWindow_release(g_native_window);
        g_native_window = NULL;
    }
    pthread_mutex_unlock(&g_state_mutex);
}

void royal_glfw_set_renderer_code(const char* renderer_code) {
    if (!renderer_code) return;
    pthread_mutex_lock(&g_state_mutex);
    strncpy(g_renderer_code, renderer_code, sizeof(g_renderer_code) - 1);
    g_renderer_code[sizeof(g_renderer_code) - 1] = '\0';
    pthread_mutex_unlock(&g_state_mutex);
}

void royal_glfw_set_cursor_grabbed(bool grabbed) {
    pthread_mutex_lock(&g_state_mutex);
    g_cursor_grabbed = grabbed;
    pthread_mutex_unlock(&g_state_mutex);
}

bool royal_glfw_is_cursor_grabbed(void) {
    pthread_mutex_lock(&g_state_mutex);
    bool g = g_cursor_grabbed;
    pthread_mutex_unlock(&g_state_mutex);
    return g;
}

void royal_glfw_push_event(const RoyalInputEvent* evt) {
    if (!evt) return;
    pthread_mutex_lock(&g_state_mutex);
    size_t next = (g_queue_tail + 1) % ROYAL_EVENT_QUEUE_SIZE;
    if (next != g_queue_head) {
        g_event_queue[g_queue_tail] = *evt;
        g_queue_tail = next;
    }
    pthread_mutex_unlock(&g_state_mutex);
}

void royal_glfw_request_close(void) {
    pthread_mutex_lock(&g_state_mutex);
    if (g_current_window) {
        g_current_window->should_close = GLFW_TRUE;
    }
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_EXIT;
    size_t next = (g_queue_tail + 1) % ROYAL_EVENT_QUEUE_SIZE;
    if (next != g_queue_head) {
        g_event_queue[g_queue_tail] = evt;
        g_queue_tail = next;
    }
    pthread_mutex_unlock(&g_state_mutex);
}

void royal_glfw_get_window_size(int* width, int* height) {
    pthread_mutex_lock(&g_state_mutex);
    if (width) *width = g_window_width;
    if (height) *height = g_window_height;
    pthread_mutex_unlock(&g_state_mutex);
}

void royal_glfw_get_cursor_pos(double* x, double* y) {
    pthread_mutex_lock(&g_state_mutex);
    if (x) *x = g_cursor_x;
    if (y) *y = g_cursor_y;
    pthread_mutex_unlock(&g_state_mutex);
}

void royal_glfw_apply_cursor_delta(double dx, double dy) {
    RoyalInputEvent evt = {0};
    evt.type = ROYAL_EVT_CURSOR_POS;
    pthread_mutex_lock(&g_state_mutex);
    g_cursor_x += dx;
    g_cursor_y += dy;
    evt.x = g_cursor_x;
    evt.y = g_cursor_y;
    size_t next = (g_queue_tail + 1) % ROYAL_EVENT_QUEUE_SIZE;
    if (next != g_queue_head) {
        g_event_queue[g_queue_tail] = evt;
        g_queue_tail = next;
    }
    pthread_mutex_unlock(&g_state_mutex);
}

/* --- Public GLFW 3.3 C API --- */

int glfwInit(void) {
    pthread_mutex_lock(&g_state_mutex);
    g_start_time_ns = now_monotonic_ns();
    pthread_mutex_unlock(&g_state_mutex);
    RLOGI("glfwInit() ready");
    return GLFW_TRUE;
}

void glfwTerminate(void) {
    pthread_mutex_lock(&g_state_mutex);
    if (g_current_window && g_current_window->display != EGL_NO_DISPLAY) {
        destroy_egl_surface_locked(g_current_window);
        if (g_current_window->context != EGL_NO_CONTEXT) {
            eglDestroyContext(g_current_window->display, g_current_window->context);
            g_current_window->context = EGL_NO_CONTEXT;
        }
        eglTerminate(g_current_window->display);
        g_current_window->display = EGL_NO_DISPLAY;
    }
    pthread_mutex_unlock(&g_state_mutex);
}

GLFWerrorfun glfwSetErrorCallback(GLFWerrorfun callback) {
    GLFWerrorfun prev = g_error_cb;
    g_error_cb = callback;
    return prev;
}

void glfwDefaultWindowHints(void) {}
void glfwWindowHint(int hint, int value) {}

GLFWmonitor* glfwGetPrimaryMonitor(void) {
    return (GLFWmonitor*)&g_dummy_monitor;
}

const GLFWvidmode* glfwGetVideoMode(GLFWmonitor* monitor) {
    return &g_vidmode;
}

GLFWwindow* glfwCreateWindow(int width, int height, const char* title, GLFWmonitor* monitor, GLFWwindow* share) {
    struct GLFWwindow* win = (struct GLFWwindow*)calloc(1, sizeof(struct GLFWwindow));
    if (!win) return NULL;
    win->display = EGL_NO_DISPLAY;
    win->surface = EGL_NO_SURFACE;
    win->context = EGL_NO_CONTEXT;
    win->swap_interval = 1;

    pthread_mutex_lock(&g_state_mutex);
    win->width = (width > 0) ? width : g_window_width;
    win->height = (height > 0) ? height : g_window_height;
    g_current_window = win;
    init_egl_for_window_locked(win);
    pthread_mutex_unlock(&g_state_mutex);

    RLOGI("glfwCreateWindow(%dx%d, \"%s\")", win->width, win->height, title ? title : "");
    return win;
}

void glfwDestroyWindow(GLFWwindow* window) {
    if (!window) return;
    pthread_mutex_lock(&g_state_mutex);
    destroy_egl_surface_locked(window);
    if (window->display != EGL_NO_DISPLAY && window->context != EGL_NO_CONTEXT) {
        eglDestroyContext(window->display, window->context);
    }
    if (g_current_window == window) g_current_window = NULL;
    pthread_mutex_unlock(&g_state_mutex);
    free(window);
}

void glfwMakeContextCurrent(GLFWwindow* window) {
    pthread_mutex_lock(&g_state_mutex);
    g_current_window = window;
    if (window && window->display != EGL_NO_DISPLAY &&
        window->surface != EGL_NO_SURFACE && window->context != EGL_NO_CONTEXT) {
        eglMakeCurrent(window->display, window->surface, window->surface, window->context);
    }
    pthread_mutex_unlock(&g_state_mutex);
}

void glfwSwapBuffers(GLFWwindow* window) {
    if (!window) return;
    pthread_mutex_lock(&g_state_mutex);
    if (window->display != EGL_NO_DISPLAY && window->surface != EGL_NO_SURFACE) {
        eglSwapBuffers(window->display, window->surface);
    }
    pthread_mutex_unlock(&g_state_mutex);
}

void glfwSwapInterval(int interval) {
    pthread_mutex_lock(&g_state_mutex);
    if (g_current_window && g_current_window->display != EGL_NO_DISPLAY) {
        g_current_window->swap_interval = interval;
        eglSwapInterval(g_current_window->display, interval);
    }
    pthread_mutex_unlock(&g_state_mutex);
}

void glfwPollEvents(void) {
    while (true) {
        RoyalInputEvent evt;
        struct GLFWwindow* win = NULL;
        pthread_mutex_lock(&g_state_mutex);
        if (g_queue_head == g_queue_tail) {
            pthread_mutex_unlock(&g_state_mutex);
            break;
        }
        evt = g_event_queue[g_queue_head];
        g_queue_head = (g_queue_head + 1) % ROYAL_EVENT_QUEUE_SIZE;
        win = g_current_window;
        pthread_mutex_unlock(&g_state_mutex);

        if (!win) continue;
        switch (evt.type) {
            case ROYAL_EVT_KEY:
                if (win->key_cb) win->key_cb(win, evt.a, evt.b, evt.c, evt.d);
                break;
            case ROYAL_EVT_MOUSE_BUTTON:
                if (win->mouse_btn_cb) win->mouse_btn_cb(win, evt.a, evt.b, evt.c);
                break;
            case ROYAL_EVT_CURSOR_POS:
                if (win->cursor_pos_cb) win->cursor_pos_cb(win, evt.x, evt.y);
                break;
            case ROYAL_EVT_SCROLL:
                if (win->scroll_cb) win->scroll_cb(win, evt.x, evt.y);
                break;
            case ROYAL_EVT_CHAR:
                if (win->char_cb) win->char_cb(win, (unsigned int)evt.a);
                break;
            case ROYAL_EVT_RESIZE:
                win->width = evt.a;
                win->height = evt.b;
                if (win->fb_size_cb) win->fb_size_cb(win, evt.a, evt.b);
                if (win->win_size_cb) win->win_size_cb(win, evt.a, evt.b);
                break;
            case ROYAL_EVT_EXIT:
                win->should_close = GLFW_TRUE;
                if (win->close_cb) win->close_cb(win);
                break;
        }
    }
}

void glfwWaitEvents(void) {
    glfwPollEvents();
}

int glfwWindowShouldClose(GLFWwindow* window) {
    return window ? window->should_close : GLFW_TRUE;
}

void glfwSetWindowShouldClose(GLFWwindow* window, int value) {
    if (window) window->should_close = value;
}

void glfwGetFramebufferSize(GLFWwindow* window, int* width, int* height) {
    royal_glfw_get_window_size(width, height);
}

void glfwGetWindowSize(GLFWwindow* window, int* width, int* height) {
    royal_glfw_get_window_size(width, height);
}

void glfwGetCursorPos(GLFWwindow* window, double* xpos, double* ypos) {
    royal_glfw_get_cursor_pos(xpos, ypos);
}

void glfwSetInputMode(GLFWwindow* window, int mode, int value) {
    if (mode == GLFW_CURSOR) {
        royal_glfw_set_cursor_grabbed(value == GLFW_CURSOR_DISABLED);
    }
}

int glfwGetInputMode(GLFWwindow* window, int mode) {
    if (mode == GLFW_CURSOR) {
        return royal_glfw_is_cursor_grabbed() ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL;
    }
    return 0;
}

void glfwSetWindowUserPointer(GLFWwindow* window, void* pointer) {
    if (window) window->user_ptr = pointer;
}

void* glfwGetWindowUserPointer(GLFWwindow* window) {
    return window ? window->user_ptr : NULL;
}

GLFWkeyfun glfwSetKeyCallback(GLFWwindow* window, GLFWkeyfun cb) {
    if (!window) return NULL;
    GLFWkeyfun prev = window->key_cb;
    window->key_cb = cb;
    return prev;
}

GLFWcharfun glfwSetCharCallback(GLFWwindow* window, GLFWcharfun cb) {
    if (!window) return NULL;
    GLFWcharfun prev = window->char_cb;
    window->char_cb = cb;
    return prev;
}

GLFWcursorposfun glfwSetCursorPosCallback(GLFWwindow* window, GLFWcursorposfun cb) {
    if (!window) return NULL;
    GLFWcursorposfun prev = window->cursor_pos_cb;
    window->cursor_pos_cb = cb;
    return prev;
}

GLFWmousebuttonfun glfwSetMouseButtonCallback(GLFWwindow* window, GLFWmousebuttonfun cb) {
    if (!window) return NULL;
    GLFWmousebuttonfun prev = window->mouse_btn_cb;
    window->mouse_btn_cb = cb;
    return prev;
}

GLFWscrollfun glfwSetScrollCallback(GLFWwindow* window, GLFWscrollfun cb) {
    if (!window) return NULL;
    GLFWscrollfun prev = window->scroll_cb;
    window->scroll_cb = cb;
    return prev;
}

GLFWframebuffersizefun glfwSetFramebufferSizeCallback(GLFWwindow* window, GLFWframebuffersizefun cb) {
    if (!window) return NULL;
    GLFWframebuffersizefun prev = window->fb_size_cb;
    window->fb_size_cb = cb;
    return prev;
}

GLFWwindowsizefun glfwSetWindowSizeCallback(GLFWwindow* window, GLFWwindowsizefun cb) {
    if (!window) return NULL;
    GLFWwindowsizefun prev = window->win_size_cb;
    window->win_size_cb = cb;
    return prev;
}

GLFWwindowclosefun glfwSetWindowCloseCallback(GLFWwindow* window, GLFWwindowclosefun cb) {
    if (!window) return NULL;
    GLFWwindowclosefun prev = window->close_cb;
    window->close_cb = cb;
    return prev;
}

double glfwGetTime(void) {
    uint64_t now = now_monotonic_ns();
    if (g_start_time_ns == 0) g_start_time_ns = now;
    return (double)(now - g_start_time_ns) / 1e9;
}

void glfwSetTime(double time_sec) {
    g_start_time_ns = now_monotonic_ns() - (uint64_t)(time_sec * 1e9);
}

const char* glfwGetVersionString(void) {
    return "3.3.9 RoyalLauncher-Android-EGL";
}
