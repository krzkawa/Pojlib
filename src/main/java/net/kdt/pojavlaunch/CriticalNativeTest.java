package net.kdt.pojavlaunch;

import androidx.annotation.Keep;

import dalvik.annotation.optimization.CriticalNative;

/** Amethyst's engine looks this class up by name to find out if the device supports CriticalNative */
@Keep
public class CriticalNativeTest {
    @CriticalNative
    public static native void testCriticalNative(int arg0, int arg1);
    public static void invokeTest() {
        testCriticalNative(0, 0);
    }
}
