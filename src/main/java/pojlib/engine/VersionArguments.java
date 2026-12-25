package pojlib.engine;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import pojlib.install.VersionInfo;

/** Reads the JVM arguments that a version json asks for */
public final class VersionArguments {
    // The launcher sets these itself, with the paths that are right on Android
    private static final String[] SET_BY_LAUNCHER = {
            "-Djava.library.path=",
            "-Dorg.lwjgl.",
            "-Djna.",
            "-Xms",
            "-Xmx"
    };

    private VersionArguments() {}

    /**
     * @param versions The version jsons, the Minecraft version first and then the mod loader
     * @return The arguments, still with the ${} placeholders of the launcher in them
     */
    public static List<String> jvmArguments(VersionInfo... versions) {
        List<String> arguments = new ArrayList<>();
        for (VersionInfo version : versions) {
            if (version.arguments == null || version.arguments.jvm == null) continue;

            for (JsonElement element : version.arguments.jvm) {
                if (element.isJsonPrimitive()) {
                    addArgument(arguments, element.getAsString());
                    continue;
                }

                JsonObject conditional = element.getAsJsonObject();
                VersionInfo.Rule[] rules = new Gson().fromJson(conditional.get("rules"), VersionInfo.Rule[].class);
                if (!Rules.allow(rules)) continue;

                JsonElement value = conditional.get("value");
                if (value.isJsonArray()) {
                    for (JsonElement part : value.getAsJsonArray()) addArgument(arguments, part.getAsString());
                } else {
                    addArgument(arguments, value.getAsString());
                }
            }
        }
        return arguments;
    }

    private static void addArgument(List<String> arguments, String argument) {
        // The classpath is added when the instance is launched
        if (argument.equals("-cp") || argument.equals("${classpath}")) return;
        for (String prefix : SET_BY_LAUNCHER) {
            if (argument.startsWith(prefix)) return;
        }
        arguments.add(argument);
    }

    /** The java program also takes "--option value", but the JVM itself only takes "--option=value" */
    static List<String> joinValues(List<String> arguments) {
        List<String> joined = new ArrayList<>();
        for (int i = 0; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            if (argument.equals("-p")) argument = "--module-path";
            boolean hasValue = argument.startsWith("--") && argument.indexOf('=') == -1
                    && i + 1 < arguments.size() && !arguments.get(i + 1).startsWith("-");
            joined.add(hasValue ? argument + "=" + arguments.get(++i) : argument);
        }
        return joined;
    }

    public static String fillPlaceholders(String argument, String nativesDirectory) {
        return argument
                .replace("${natives_directory}", nativesDirectory)
                .replace("${launcher_name}", "QuestCraft")
                .replace("${launcher_version}", "6");
    }
}
