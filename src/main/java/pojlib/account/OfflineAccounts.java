package pojlib.account;

import com.google.gson.JsonParseException;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

import pojlib.util.GsonUtils;

/**
 * Accounts that are only a name, for singleplayer and for servers that don't check accounts.
 * They work only while an official account is added: one that signed in with Microsoft and owns Minecraft.
 */
public final class OfflineAccounts {
    // The same rule that Minecraft has for the names of official accounts
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private OfflineAccounts() {}

    /** @return True if an account that owns Minecraft is saved in this folder */
    public static boolean areUnlocked(File accountsDir) {
        File[] files = accountsDir.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return false;

        for (File file : files) {
            try {
                if (isOfficial(GsonUtils.jsonFileToObject(file.getPath(), MinecraftAccount.class))) return true;
            } catch (JsonParseException e) {
                // A file that can't be read doesn't count as an account
            }
        }
        return false;
    }

    static boolean isOfficial(MinecraftAccount account) {
        // Accounts that don't own the game are saved in demo mode with the token "0"
        return account != null && !account.isDemoMode && !account.isOffline
                && account.uuid != null && !account.uuid.isEmpty()
                && account.accessToken != null && !account.accessToken.isEmpty() && !account.accessToken.equals("0");
    }

    /**
     * Creates an offline account and saves it.
     *
     * @throws IOException If the account can't be created, with a message for the player
     */
    public static MinecraftAccount create(File accountsDir, String name) throws IOException {
        if (!areUnlocked(accountsDir)) {
            throw new IOException("Add an official Minecraft account first. Offline accounts are available after that.");
        }

        name = name == null ? "" : name.trim();
        if (!NAME.matcher(name).matches()) {
            throw new IOException("The name needs 3 to 16 characters: letters, numbers and underscores.");
        }

        MinecraftAccount account = new MinecraftAccount();
        account.username = name;
        account.uuid = uuidFor(name);
        account.accessToken = "0";
        account.isOffline = true;

        File file = new File(accountsDir, account.uuid + ".json");
        if (file.exists()) {
            throw new IOException("There already is an offline account with this name.");
        }
        GsonUtils.objectToJsonFile(file.getPath(), account);
        if (!file.isFile() || file.length() == 0) {
            throw new IOException("The account couldn't be saved. Is the storage full?");
        }
        return account;
    }

    /** The UUID that Minecraft itself gives to a player with this name when accounts aren't checked */
    static String uuidFor(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)).toString();
    }
}
