package pojlib.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Libraries that mods bring for desktop Linux, and that the engine has for Android.
 * A mod unpacks its library and loads that file. MojoLauncher's native code then loads ours from the app instead.
 */
public final class NativeReplacements {
    /**
     * Simple Voice Chat unpacks each codec to a folder with the MD5 of the file. All versions of the mod since 2.6
     * have these. engine/voicechat/build.sh builds ours from the same source, so they have the same functions.
     * Without a replacement the mod uses its slower Opus in Java, and has no noise suppression or volume control.
     */
    static final String[][] VOICE_CHAT = {
            {"libopus4j", "0c14ef959ab7d20b13b3d22401544f72"},
            {"librnnoise4j", "9770d98d0e7e5c88c2ee922fe7af3f2b"},
            {"liblame4j", "79a066a7234e402c7651dc4c6cdf2cbf"},
            {"libspeex4j", "f00bcd09378097fe9d40837083d60518"},
    };

    private NativeReplacements() {}

    /** @return the folder and file name of every library that is replaced, in the form that the native code takes */
    static String asPathList() {
        List<String> paths = new ArrayList<>();
        for (String[] library : VOICE_CHAT) {
            paths.add(library[0] + "-" + library[1] + "/" + library[0] + ".so");
        }
        return String.join(":", paths);
    }
}
