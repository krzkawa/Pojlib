package pojlib.engine;

import pojlib.install.VersionInfo;

/** Evaluates the rules of a version json for the platform the game sees, which is Linux on arm64 */
final class Rules {
    private static final String OS_NAME = "linux";
    private static final String OS_ARCH = "aarch64";

    private Rules() {}

    static boolean allow(VersionInfo.Rule[] rules) {
        if (rules == null || rules.length == 0) return true;

        // The last matching rule wins
        boolean allowed = false;
        for (VersionInfo.Rule rule : rules) {
            if (matches(rule)) allowed = "allow".equals(rule.action);
        }
        return allowed;
    }

    private static boolean matches(VersionInfo.Rule rule) {
        // None of the optional launcher features (demo, quick play, custom resolution) are used
        if (rule.features != null && rule.features.containsValue(true)) return false;
        if (rule.os == null) return true;
        if (rule.os.name != null && !rule.os.name.equals(OS_NAME)) return false;
        return rule.os.arch == null || rule.os.arch.equals(OS_ARCH);
    }
}
