package com.example.data.runtime

import android.util.Log
import android.view.Surface
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Direct JNI bridge to Royal Launcher's compiled `libpojavexec.so` and `libglfw.so` (`arm64-v8a`).
 * Method names and signatures match `app/src/main/cpp/royal_pojavexec.c`.
 */
object RoyalNativeBridge {
    private const val TAG = "RoyalNativeBridge"

    const val GLFW_RELEASE = 0
    const val GLFW_PRESS = 1
    const val GLFW_REPEAT = 2

    const val GLFW_MOUSE_BUTTON_LEFT = 0
    const val GLFW_MOUSE_BUTTON_RIGHT = 1
    const val GLFW_MOUSE_BUTTON_MIDDLE = 2

    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    private val logListeners = CopyOnWriteArrayList<(String) -> Unit>()
    private val exitListeners = CopyOnWriteArrayList<(Int) -> Unit>()

    init {
        loadLibraries()
    }

    @Synchronized
    fun loadLibraries(): Boolean {
        if (isNativeLoaded) return true
        return try {
            System.loadLibrary("glfw")
            System.loadLibrary("pojavexec")
            isNativeLoaded = true
            loadError = null
            Log.i(TAG, "Loaded libglfw.so + libpojavexec.so")
            true
        } catch (t: Throwable) {
            isNativeLoaded = false
            loadError = t.localizedMessage ?: t.javaClass.simpleName
            Log.w(TAG, "Native libraries unavailable in this build/ABI: $loadError")
            false
        }
    }

    fun addLogListener(listener: (String) -> Unit) {
        logListeners.addIfAbsent(listener)
    }

    fun removeLogListener(listener: (String) -> Unit) {
        logListeners.remove(listener)
    }

    fun addExitListener(listener: (Int) -> Unit) {
        exitListeners.addIfAbsent(listener)
    }

    fun removeExitListener(listener: (Int) -> Unit) {
        exitListeners.remove(listener)
    }

    @JvmStatic
    fun onNativeLog(line: String) {
        logListeners.forEach { listener ->
            runCatching { listener(line) }
        }
    }

    @JvmStatic
    fun onNativeExit(exitCode: Int) {
        exitListeners.forEach { listener ->
            runCatching { listener(exitCode) }
        }
    }

    // --- Safe Kotlin wrappers ---

    fun attachSurface(surface: Surface?, width: Int, height: Int) {
        if (!isNativeLoaded) return
        runCatching { nativeAttachSurface(surface, width, height) }
    }

    fun detachSurface() {
        if (!isNativeLoaded) return
        runCatching { nativeDetachSurface() }
    }

    fun setRenderer(rendererCode: String) {
        if (!isNativeLoaded) return
        runCatching { nativeSetRenderer(rendererCode) }
    }

    fun launchJvm(
        javaHome: String,
        libJvmPath: String,
        jvmArgs: Array<String>,
        mainClass: String,
        appArgs: Array<String>,
        gameDir: String,
    ): Int {
        if (!loadLibraries()) return -100
        return nativeLaunchJvm(javaHome, libJvmPath, jvmArgs, mainClass, appArgs, gameDir)
    }

    fun requestExit() {
        if (!isNativeLoaded) return
        runCatching { nativeRequestExit() }
    }

    fun sendKeyEvent(glfwKey: Int, scancode: Int = 0, action: Int, mods: Int = 0) {
        if (!isNativeLoaded) return
        runCatching { nativeSendKeyEvent(glfwKey, scancode, action, mods) }
    }

    fun sendMouseButton(button: Int, action: Int, mods: Int = 0) {
        if (!isNativeLoaded) return
        runCatching { nativeSendMouseButton(button, action, mods) }
    }

    fun sendCursorPos(x: Double, y: Double) {
        if (!isNativeLoaded) return
        runCatching { nativeSendCursorPos(x, y) }
    }

    fun sendCursorDelta(dx: Double, dy: Double) {
        if (!isNativeLoaded) return
        runCatching { nativeSendCursorDelta(dx, dy) }
    }

    fun sendScroll(xOffset: Double, yOffset: Double) {
        if (!isNativeLoaded) return
        runCatching { nativeSendScroll(xOffset, yOffset) }
    }

    fun sendChar(codepoint: Int) {
        if (!isNativeLoaded) return
        runCatching { nativeSendChar(codepoint) }
    }

    fun sendText(text: String) {
        if (!isNativeLoaded) return
        text.codePoints().forEach { cp ->
            when (cp) {
                '\n'.code -> {
                    sendKeyEvent(257, 0, GLFW_PRESS)
                    sendKeyEvent(257, 0, GLFW_RELEASE)
                }
                else -> sendChar(cp)
            }
        }
    }

    fun setCursorGrabbed(grabbed: Boolean) {
        if (!isNativeLoaded) return
        runCatching { nativeSetCursorGrabbed(grabbed) }
    }

    fun isRunning(): Boolean {
        if (!isNativeLoaded) return false
        return runCatching { nativeIsRunning() }.getOrDefault(false)
    }

    fun getEngineInfo(): String {
        if (!isNativeLoaded) return "Native engine not loaded (${loadError ?: "missing .so"})"
        return runCatching { nativeGetEngineInfo() }.getOrDefault("RoyalNative (unavailable)")
    }

    /**
     * Translates Royal Launcher virtual button key codes (e.g. `KEY_SPACE`, `MOUSE_LEFT`,
     * `KEY_LSHIFT`) into real GLFW 3.3 key/button events on the native queue.
     */
    fun dispatchVirtualControlKey(keyName: String, isDown: Boolean) {
        val action = if (isDown) GLFW_PRESS else GLFW_RELEASE
        when (keyName) {
            "MOUSE_LEFT" -> sendMouseButton(GLFW_MOUSE_BUTTON_LEFT, action)
            "MOUSE_RIGHT" -> sendMouseButton(GLFW_MOUSE_BUTTON_RIGHT, action)
            "MOUSE_MIDDLE" -> sendMouseButton(GLFW_MOUSE_BUTTON_MIDDLE, action)
            "MOUSE_TOGGLE" -> if (isDown) setCursorGrabbed(false)
            else -> {
                val glfwCode = keyNameToGlfw(keyName)
                if (glfwCode > 0) sendKeyEvent(glfwCode, 0, action)
            }
        }
    }

    fun keyNameToGlfw(key: String): Int = when (key) {
        "KEY_SPACE" -> 32
        "KEY_W" -> 87
        "KEY_A" -> 65
        "KEY_S" -> 83
        "KEY_D" -> 68
        "KEY_E" -> 69
        "KEY_Q" -> 81
        "KEY_F" -> 70
        "KEY_T" -> 84
        "KEY_C" -> 67
        "KEY_R" -> 82
        "KEY_TAB" -> 258
        "KEY_ENTER" -> 257
        "KEY_BACKSPACE" -> 259
        "KEY_ESCAPE" -> 256
        "KEY_LSHIFT" -> 340
        "KEY_LCTRL" -> 341
        "KEY_LALT" -> 342
        "KEY_F1" -> 290
        "KEY_F2" -> 291
        "KEY_F3" -> 292
        "KEY_F5" -> 294
        "KEY_F11" -> 300
        "KEY_1" -> 49; "KEY_2" -> 50; "KEY_3" -> 51
        "KEY_4" -> 52; "KEY_5" -> 53; "KEY_6" -> 54
        "KEY_7" -> 55; "KEY_8" -> 56; "KEY_9" -> 57
        else -> -1
    }

    // --- Native methods implemented in royal_pojavexec.c ---

    @JvmStatic private external fun nativeAttachSurface(surface: Surface?, width: Int, height: Int)
    @JvmStatic private external fun nativeDetachSurface()
    @JvmStatic private external fun nativeSetRenderer(rendererCode: String)
    @JvmStatic private external fun nativeLaunchJvm(
        javaHome: String,
        libJvmPath: String,
        jvmArgs: Array<String>,
        mainClass: String,
        appArgs: Array<String>,
        gameDir: String,
    ): Int
    @JvmStatic private external fun nativeRequestExit()
    @JvmStatic private external fun nativeSendKeyEvent(glfwKey: Int, scancode: Int, action: Int, mods: Int)
    @JvmStatic private external fun nativeSendMouseButton(button: Int, action: Int, mods: Int)
    @JvmStatic private external fun nativeSendCursorPos(x: Double, y: Double)
    @JvmStatic private external fun nativeSendCursorDelta(dx: Double, dy: Double)
    @JvmStatic private external fun nativeSendScroll(xOffset: Double, yOffset: Double)
    @JvmStatic private external fun nativeSendChar(codepoint: Int)
    @JvmStatic private external fun nativeSetCursorGrabbed(grabbed: Boolean)
    @JvmStatic private external fun nativeIsRunning(): Boolean
    @JvmStatic private external fun nativeGetEngineInfo(): String
}
