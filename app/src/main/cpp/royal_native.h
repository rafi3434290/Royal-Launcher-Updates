/*
 * Royal Launcher Native Execution Engine (GPL-3.0)
 * Copyright (C) 2026 Royal Launcher contributors
 * Compatible with PojavLauncher's open-source native ABI contract.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

#ifndef ROYAL_NATIVE_H
#define ROYAL_NATIVE_H

#include <android/log.h>
#include <android/native_window.h>
#include <stdbool.h>
#include <stdint.h>

#define ROYAL_LOG_TAG "RoyalNative"
#define RLOGI(...) __android_log_print(ANDROID_LOG_INFO, ROYAL_LOG_TAG, __VA_ARGS__)
#define RLOGW(...) __android_log_print(ANDROID_LOG_WARN, ROYAL_LOG_TAG, __VA_ARGS__)
#define RLOGE(...) __android_log_print(ANDROID_LOG_ERROR, ROYAL_LOG_TAG, __VA_ARGS__)

#define ROYAL_EVENT_QUEUE_SIZE 512

typedef enum RoyalEventType {
    ROYAL_EVT_KEY = 1,
    ROYAL_EVT_MOUSE_BUTTON = 2,
    ROYAL_EVT_CURSOR_POS = 3,
    ROYAL_EVT_SCROLL = 4,
    ROYAL_EVT_CHAR = 5,
    ROYAL_EVT_RESIZE = 6,
    ROYAL_EVT_EXIT = 7
} RoyalEventType;

typedef struct RoyalInputEvent {
    RoyalEventType type;
    int32_t a;
    int32_t b;
    int32_t c;
    int32_t d;
    double x;
    double y;
} RoyalInputEvent;

/* Shared functions exported by libglfw.so for libpojavexec.so */
void royal_glfw_set_native_window(ANativeWindow* window, int width, int height);
void royal_glfw_clear_native_window(void);
void royal_glfw_set_renderer_code(const char* renderer_code);
void royal_glfw_set_cursor_grabbed(bool grabbed);
bool royal_glfw_is_cursor_grabbed(void);
void royal_glfw_push_event(const RoyalInputEvent* evt);
void royal_glfw_request_close(void);
void royal_glfw_get_window_size(int* width, int* height);
void royal_glfw_get_cursor_pos(double* x, double* y);
void royal_glfw_apply_cursor_delta(double dx, double dy);

#endif /* ROYAL_NATIVE_H */
