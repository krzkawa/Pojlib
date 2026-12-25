package git.artdeell.mojo;

import androidx.annotation.Keep;

import pojlib.util.Logger;

/** Called by MojoLauncher's native code */
@Keep
public final class CallbackBridge {
    private CallbackBridge() {}

    /** Has to be called before the game starts */
    public static native void minibridgeInit();

    // The browser would open behind the game, where the player can't see it
    @SuppressWarnings("unused")
    private static void openLink(String link) {
        Logger.getInstance().appendToLog("The game wants to open " + link);
    }

    static {
        System.loadLibrary("mojort");
    }
}
