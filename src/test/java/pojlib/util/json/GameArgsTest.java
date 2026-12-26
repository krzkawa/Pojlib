package pojlib.util.json;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.util.List;

import pojlib.API;
import pojlib.account.MinecraftAccount;

public class GameArgsTest {
    @After
    public void reset() {
        API.quickPlayWorld = null;
    }

    private static List<String> args() {
        MinecraftAccount account = new MinecraftAccount();
        account.username = "DemoMode";
        account.uuid = "00000000-0000-0000-0000-000000000000";
        account.accessToken = "0";
        account.isDemoMode = true;
        MinecraftInstances.Instance instance = new MinecraftInstances.Instance();
        instance.versionName = "26.4.1";
        return instance.generateGameArgs(account);
    }

    @Test
    public void opensTheTitleScreenByDefault() {
        assertFalse(args().contains("--quickPlaySingleplayer"));
    }

    @Test
    public void opensAWorldAndStaysInDemoMode() {
        API.quickPlayWorld = "Test World";
        List<String> args = args();
        assertEquals("Test World", args.get(args.indexOf("--quickPlaySingleplayer") + 1));
        assertTrue(args.contains("--demo"));
    }
}
