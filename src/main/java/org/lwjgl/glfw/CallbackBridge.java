package org.lwjgl.glfw;

import android.app.Activity;
import android.content.*;

import java.util.ArrayList;

import git.artdeell.dnbootstrap.glfw.GLFW;
import git.artdeell.dnbootstrap.glfw.GLFWClipboard;
import pojlib.UnityPlayerActivity;
import pojlib.input.GrabListener;
import pojlib.input.LwjglGlfwKeycode;

public class CallbackBridge {
    private static volatile boolean isGrabbing = false;
    private static final ArrayList<GrabListener> grabListeners = new ArrayList<>();

    // Input from before the game reads it, like in the launcher's menus, would fill up its queue
    private static volatile boolean gameHasGlfw = false;

    public static volatile int windowWidth, windowHeight;
    public static volatile int physicalWidth, physicalHeight;
    public static float mouseX, mouseY;
    public volatile static boolean holdingAlt, holdingCapslock, holdingCtrl,
            holdingNumlock, holdingShift;

    public static void putMouseEventWithCoords(int button, float x, float y) {
        putMouseEventWithCoords(button, true, x, y);
    }

    public static void putMouseEventWithCoords(int button, boolean isDown, float x, float y /* , int dz, long nanos */) {
        sendCursorPos(x, y);
        sendMouseKeycode(button, CallbackBridge.getCurrentMods(), isDown);
    }


    public static void sendCursorPos(float x, float y) {
        mouseX = x;
        mouseY = y;
        if (gameHasGlfw) GLFW.sendMousePosition0(mouseX, mouseY);
    }

    public static void sendKeycode(int keycode, char keychar, int scancode, int modifiers, boolean isDown) {
        if (!gameHasGlfw) return;
        // GLFW finds the scancode itself
        if (keycode != 0) GLFW.sendKeyEvent(keycode, isDown ? 1 : 0, modifiers);
        if (isDown && keychar != '\u0000') sendChar(keychar, modifiers);
    }

    public static void sendChar(char keychar, int modifiers){
        if (gameHasGlfw) GLFW.sendBulkUnicodeEvent(String.valueOf(keychar), modifiers);
    }

    public static void sendKeyPress(int keyCode, int modifiers, boolean status) {
        sendKeyPress(keyCode, 0, modifiers, status);
    }

    public static void sendKeyPress(int keyCode, int scancode, int modifiers, boolean status) {
        sendKeyPress(keyCode, '\u0000', scancode, modifiers, status);
    }

    public static void sendKeyPress(int keyCode, char keyChar, int scancode, int modifiers, boolean status) {
        CallbackBridge.sendKeycode(keyCode, keyChar, scancode, modifiers, status);
    }

    public static void sendKeyPress(int keyCode) {
        sendKeyPress(keyCode, CallbackBridge.getCurrentMods(), true);
        sendKeyPress(keyCode, CallbackBridge.getCurrentMods(), false);
    }

    public static void sendMouseButton(int button, boolean status) {
        CallbackBridge.sendMouseKeycode(button, CallbackBridge.getCurrentMods(), status);
    }

    public static void sendMouseKeycode(int button, int modifiers, boolean isDown) {
        // if (isGrabbing()) DEBUG_STRING.append("MouseGrabStrace: " + android.util.Log.getStackTraceString(new Throwable()) + "\n");
        if (gameHasGlfw) GLFW.sendMouseEvent(button, isDown ? 1 : 0, modifiers);
    }

    public static void sendMouseKeycode(int keycode) {
        sendMouseKeycode(keycode, CallbackBridge.getCurrentMods(), true);
        sendMouseKeycode(keycode, CallbackBridge.getCurrentMods(), false);
    }

    public static void sendScroll(double xoffset, double yoffset) {
        if (gameHasGlfw) GLFW.sendScrollEvent(xoffset, yoffset);
    }

    public static boolean isGrabbing() {
        // Avoid going through the JNI each time.
        return isGrabbing;
    }

    public static int getCurrentMods() {
        int currMods = 0;
        if (holdingAlt) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_ALT;
        } if (holdingCapslock) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_CAPS_LOCK;
        } if (holdingCtrl) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_CONTROL;
        } if (holdingNumlock) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_NUM_LOCK;
        } if (holdingShift) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_SHIFT;
        }
        return currMods;
    }

    public static void setModifiers(int keyCode, boolean isDown){
        switch (keyCode){
            case LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT:
                CallbackBridge.holdingShift = isDown;
                return;

            case LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL:
                CallbackBridge.holdingCtrl = isDown;
                return;

            case LwjglGlfwKeycode.GLFW_KEY_LEFT_ALT:
                CallbackBridge.holdingAlt = isDown;
                return;

            case LwjglGlfwKeycode.GLFW_KEY_CAPS_LOCK:
                CallbackBridge.holdingCapslock = isDown;
                return;

            case LwjglGlfwKeycode.GLFW_KEY_NUM_LOCK:
                CallbackBridge.holdingNumlock = isDown;
        }
    }

    /** Listen to the game's side of GLFW. Has to be called before the game starts. */
    public static void prepare(int width, int height) {
        windowWidth = width;
        windowHeight = height;
        GLFW.setInitCallback(() -> gameHasGlfw = true);
        GLFW.setGrabListener(grabbing -> isGrabbing = grabbing);
        GLFW.setPositionCallback((x, y) -> {
            mouseX = (float) x;
            mouseY = (float) y;
        });
        // The player can't see a cursor in VR, Vivecraft draws its own
        GLFW.setCursorCallback(cursor -> {});
        // QuestCraft turns gamepads into keyboard and mouse input instead, so the state that mods can
        // read through GLFW stays empty
        GLFW.setGamepadEnableHandler(() -> {});
        GLFW.setClipboardImpl(new GLFWClipboard() {
            @Override
            public String getClipboardString() {
                ClipboardManager clipboard = UnityPlayerActivity.GLOBAL_CLIPBOARD;
                ClipData clip = clipboard.getPrimaryClip();
                if (clip == null || clip.getItemCount() == 0) return "";
                CharSequence text = clip.getItemAt(0).getText();
                return text == null ? "" : text.toString();
            }

            @Override
            public void setClipboardString(String text) {
                UnityPlayerActivity.GLOBAL_CLIPBOARD.setPrimaryClip(ClipData.newPlainText("Copy", text));
            }
        });
    }

    // Called from the engine when the game exits
    public static void restartUnitySession(Activity activity) {
        UnityPlayerActivity unity = (UnityPlayerActivity) activity;
        unity.reinitUnity();
    }

    public static void addGrabListener(GrabListener listener) {
        synchronized (grabListeners) {
            listener.onGrabState(isGrabbing);
            grabListeners.add(listener);
        }
    }
    public static void removeGrabListener(GrabListener listener) {
        synchronized (grabListeners) {
            grabListeners.remove(listener);
        }
    }
}
