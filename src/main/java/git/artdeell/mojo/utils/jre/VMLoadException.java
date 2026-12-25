package git.artdeell.mojo.utils.jre;

import androidx.annotation.Keep;

/** Thrown by MojoLauncher's native code when the JVM or the main class can't be started */
@Keep
public final class VMLoadException extends Exception {
    // In the order of load_stages.h
    private static final String[] STAGES = {
            "loading the runtime", "creating the JVM", "finding libjava", "finding the class loader",
            "hooking the class loader", "loading the classpath", "running the main class"
    };

    public final int stage;
    /** One of the error codes of JNI */
    public final int errorCode;

    // Called by native code
    public VMLoadException(String info, int stage, int errorCode) {
        super("Java failed while " + (stage >= 0 && stage < STAGES.length ? STAGES[stage] : "starting")
                + ": " + info + " (" + errorCode + ")");
        this.stage = stage;
        this.errorCode = errorCode;
    }
}
