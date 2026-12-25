package org.questcraft.bridge;

/**
 * Tells the launcher when the game exits. The game shares its process with Unity, so without this
 * the user would be left in an empty scene after quitting to the desktop or a crash.
 */
public final class LauncherBridge {
    private LauncherBridge() {}

    // Called by the JVM before the game's main method, because of the -javaagent argument
    public static void premain(String arguments) {
        System.loadLibrary("questcraft_bridge");
        Runtime.getRuntime().addShutdownHook(new Thread(LauncherBridge::restartUnitySession, "QuestCraft exit"));
    }

    private static native void restartUnitySession();
}
