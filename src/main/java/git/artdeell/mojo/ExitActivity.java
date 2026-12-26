package git.artdeell.mojo;

import android.content.Context;
import android.os.Process;
import android.util.Log;

import androidx.annotation.Keep;

import org.lwjgl.glfw.CallbackBridge;

import pojlib.UnityPlayerActivity;
import pojlib.engine.JvmLauncher;
import pojlib.util.Logger;

/**
 * MojoLauncher's native code calls this when the game's JVM exits or crashes. MojoLauncher shows a
 * dialog here, but a 2D dialog can't be used from inside a headset, so go back to the launcher.
 */
@Keep
public final class ExitActivity {
    private static final long RESTART_TIMEOUT_MS = 10000;

    private ExitActivity() {}

    // Called by native code, on a thread of its own. The process still has to be ended here.
    public static void showExitMessage(Context context, int code, boolean isSignal) {
        try {
            Logger.getInstance().appendToLog(isSignal ? "The game crashed" : "The game exited with code " + code);
            if (!JvmLauncher.onExit()) {
                // Replaces the process
                CallbackBridge.restartUnitySession((UnityPlayerActivity) context);
                Thread.sleep(RESTART_TIMEOUT_MS);
            }
        } catch (Throwable e) {
            Log.e("QuestCraft", "Couldn't return to the launcher", e);
        }
        Process.killProcess(Process.myPid());
    }
}
