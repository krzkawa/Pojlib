package pojlib.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import pojlib.util.GsonUtils;
import pojlib.util.json.MinecraftInstances;

public class OfflineAccountsTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private void save(String uuid, String token, boolean demo) {
        MinecraftAccount account = new MinecraftAccount();
        account.username = "Player";
        account.uuid = uuid;
        account.accessToken = token;
        account.isDemoMode = demo;
        GsonUtils.objectToJsonFile(folder.getRoot() + "/" + uuid + ".json", account);
    }

    private void addOfficialAccount() {
        save("069a79f4-44e9-4726-a5be-fca90e38aaf5", "token", false);
    }

    private void assertLocked() {
        assertFalse(OfflineAccounts.areUnlocked(folder.getRoot()));
        IOException e = assertThrows(IOException.class, () -> OfflineAccounts.create(folder.getRoot(), "Steve"));
        assertTrue(e.getMessage(), e.getMessage().contains("official"));
        assertFalse(new File(folder.getRoot(), OfflineAccounts.uuidFor("Steve") + ".json").exists());
    }

    @Test
    public void lockedWithoutAccounts() {
        assertLocked();
        assertFalse(OfflineAccounts.areUnlocked(new File(folder.getRoot(), "missing")));
    }

    @Test
    public void demoAccountDoesNotUnlock() {
        save("00000000-0000-0000-0000-000000000000", "0", true);
        assertLocked();
    }

    @Test
    public void brokenFilesDoNotUnlock() throws IOException {
        Files.write(folder.newFile("a.json").toPath(), "{broken".getBytes());
        folder.newFile("empty.json");
        assertLocked();
        addOfficialAccount();
        assertTrue(OfflineAccounts.areUnlocked(folder.getRoot()));
    }

    @Test
    public void officialAccountUnlocks() throws IOException {
        addOfficialAccount();
        MinecraftAccount created = OfflineAccounts.create(folder.getRoot(), " Steve ");
        MinecraftAccount loaded = MinecraftAccount.load(folder.getRoot().getPath(), created.uuid);
        assertEquals("Steve", loaded.username);
        assertTrue(loaded.isOffline);
        assertFalse(loaded.isDemoMode);
    }

    @Test
    public void offlineAccountDoesNotKeepItselfUnlocked() throws IOException {
        addOfficialAccount();
        OfflineAccounts.create(folder.getRoot(), "Alex");
        assertTrue(new File(folder.getRoot(), "069a79f4-44e9-4726-a5be-fca90e38aaf5.json").delete());
        assertLocked();
    }

    @Test
    public void refusesBadAndUsedNames() throws IOException {
        addOfficialAccount();
        for (String name : new String[] {null, "", "ab", "seventeen_letters", "with space", "../../evil", "zażółć"}) {
            assertThrows(name, IOException.class, () -> OfflineAccounts.create(folder.getRoot(), name));
        }
        OfflineAccounts.create(folder.getRoot(), "Steve");
        assertThrows(IOException.class, () -> OfflineAccounts.create(folder.getRoot(), "Steve"));
    }

    @Test
    public void sameUuidAsMinecraft() {
        // From a server that doesn't check accounts
        assertEquals("b50ad385-829d-3141-a216-7e7d7539ba7f", OfflineAccounts.uuidFor("Notch"));
    }

    @Test
    public void startsTheFullGame() throws IOException {
        addOfficialAccount();
        MinecraftInstances.Instance instance = new MinecraftInstances.Instance();
        instance.versionName = "26.2";
        instance.gameDir = "/game";
        instance.assetsDir = "/assets";
        instance.assetIndex = "1";
        List<String> args = instance.generateGameArgs(OfflineAccounts.create(folder.getRoot(), "Steve"));
        assertEquals("Steve", args.get(args.indexOf("--username") + 1));
        assertEquals("legacy", args.get(args.indexOf("--userType") + 1));
        assertFalse(args.contains("--demo"));
    }
}
