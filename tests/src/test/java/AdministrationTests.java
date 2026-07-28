import arc.*;
import arc.struct.*;
import mindustry.net.*;
import mindustry.net.Administration.*;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;

/** Tests for server administration: bans, whitelists, admins and configs. */
public class AdministrationTests{
    Administration admins;

    @BeforeAll
    static void launchApplication(){
        ApplicationTests.launchApplication();
    }

    @BeforeEach
    void createAdmins(){
        //a standalone instance is used so that global server state is left alone
        admins = new Administration();
        admins.playerInfo.clear();
        admins.bannedIPs.clear();
        admins.whitelist.clear();
        admins.subnetBans.clear();
        admins.kickedIPs.clear();
    }

    @Test
    void playerJoinTracksNamesAndIPs(){
        admins.updatePlayerJoined("uuid1", "1.2.3.4", "player");
        admins.updatePlayerJoined("uuid1", "1.2.3.5", "renamed");
        admins.updatePlayerJoined("uuid1", "1.2.3.5", "renamed");

        PlayerInfo info = admins.getInfo("uuid1");

        assertEquals(3, info.timesJoined);
        assertEquals("renamed", info.lastName);
        assertEquals("1.2.3.5", info.lastIP);
        assertEquals(Seq.with("player", "renamed"), info.names);
        assertEquals(Seq.with("1.2.3.4", "1.2.3.5"), info.ips);
    }

    @Test
    void getInfoCreatesOptionalDoesNot(){
        assertNull(admins.getInfoOptional("unknown"));
        assertNotNull(admins.getInfo("unknown"));
        assertNotNull(admins.getInfoOptional("unknown"));
    }

    @Test
    void banAndUnbanById(){
        admins.updatePlayerJoined("uuid1", "1.2.3.4", "player");

        assertTrue(admins.banPlayerID("uuid1"));
        //banning twice reports no change
        assertFalse(admins.banPlayerID("uuid1"));
        assertTrue(admins.isIDBanned("uuid1"));
        assertEquals(1, admins.getBanned().size);

        assertTrue(admins.unbanPlayerID("uuid1"));
        assertFalse(admins.unbanPlayerID("uuid1"));
        assertFalse(admins.isIDBanned("uuid1"));
        assertEquals(0, admins.getBanned().size);
    }

    @Test
    void banByIPAlsoBansMatchingPlayers(){
        admins.updatePlayerJoined("uuid1", "1.2.3.4", "player");
        admins.updatePlayerJoined("uuid2", "5.6.7.8", "other");

        assertTrue(admins.banPlayerIP("1.2.3.4"));
        assertFalse(admins.banPlayerIP("1.2.3.4"));

        assertTrue(admins.isIPBanned("1.2.3.4"));
        assertTrue(admins.isIDBanned("uuid1"));
        assertFalse(admins.isIDBanned("uuid2"));
        assertEquals(Seq.with("1.2.3.4"), admins.getBannedIPs());

        assertTrue(admins.unbanPlayerIP("1.2.3.4"));
        assertFalse(admins.isIPBanned("1.2.3.4"));
        assertFalse(admins.isIDBanned("uuid1"));
    }

    @Test
    void unbanByIdRemovesIPBans(){
        admins.updatePlayerJoined("uuid1", "1.2.3.4", "player");
        admins.banPlayerIP("1.2.3.4");

        assertTrue(admins.unbanPlayerID("uuid1"));
        assertEquals(0, admins.getBannedIPs().size);
    }

    @Test
    void subnetBans(){
        admins.addSubnetBan("192.168.");

        assertTrue(admins.isSubnetBanned("192.168.1.1"));
        assertFalse(admins.isSubnetBanned("192.169.1.1"));
        assertEquals(Seq.with("192.168."), admins.getSubnetBans());

        admins.removeSubnetBan("192.168.");
        assertFalse(admins.isSubnetBanned("192.168.1.1"));
    }

    @Test
    void dosBlacklist(){
        assertFalse(admins.isDosBlacklisted("1.2.3.4"));

        admins.blacklistDos("1.2.3.4");
        assertTrue(admins.isDosBlacklisted("1.2.3.4"));

        admins.unBlacklistDos("1.2.3.4");
        assertFalse(admins.isDosBlacklisted("1.2.3.4"));
    }

    @Test
    void kickTimeUsesLongestDuration(){
        assertEquals(0, admins.getKickTime("uuid1", "1.2.3.4"));

        admins.handleKicked("uuid1", "1.2.3.4", 60_000);
        long first = admins.getKickTime("uuid1", "1.2.3.4");
        assertTrue(first > 0);

        //a shorter kick must not reduce the existing kick time
        admins.handleKicked("uuid1", "1.2.3.4", 1);
        assertEquals(first, admins.getKickTime("uuid1", "1.2.3.4"));
        assertEquals(2, admins.getInfo("uuid1").timesKicked);
    }

    @Test
    void adminStatusRequiresUsid(){
        assertFalse(admins.adminPlayer("uuid1", "usid1"));
        assertTrue(admins.adminPlayer("uuid1", "usid1"));

        assertTrue(admins.isAdmin("uuid1", "usid1"));
        assertFalse(admins.isAdmin("uuid1", "wrongUsid"));
        assertEquals(1, admins.getAdmins().size);

        assertTrue(admins.unAdminPlayer("uuid1"));
        assertFalse(admins.unAdminPlayer("uuid1"));
        assertFalse(admins.isAdmin("uuid1", "usid1"));
    }

    @Test
    void whitelisting(){
        boolean previous = Config.whitelist.bool();
        try{
            Config.whitelist.set(true);
            admins.adminPlayer("uuid1", "usid1");

            assertFalse(admins.isWhitelisted("uuid1", "usid1"));
            assertTrue(admins.whitelist("uuid1"));
            assertFalse(admins.whitelist("uuid1"));
            assertTrue(admins.isWhitelisted("uuid1", "usid1"));
            assertEquals(1, admins.getWhitelisted().size);

            assertTrue(admins.unwhitelist("uuid1"));
            assertFalse(admins.unwhitelist("uuid1"));
            assertFalse(admins.isWhitelisted("uuid1", "usid1"));

            //everyone is whitelisted when the whitelist is off
            Config.whitelist.set(false);
            assertTrue(admins.isWhitelisted("uuid1", "usid1"));
        }finally{
            Config.whitelist.set(previous);
        }
    }

    @Test
    void findPlayers(){
        admins.updatePlayerJoined("uuid1", "1.2.3.4", "[red]Colored");
        admins.updatePlayerJoined("uuid2", "1.2.3.4", "other");

        assertEquals(1, admins.findByName("[red]Colored").size);
        assertEquals(1, admins.findByName("uuid1").size);
        //IPs and UUIDs are searched too
        assertEquals(2, admins.findByName("1.2.3.4").size);
        assertEquals(0, admins.findByName("nobody").size);

        assertEquals(1, admins.searchNames("color").size);
        assertEquals(2, admins.findByIPs("1.2.3.4").size);
        assertNotNull(admins.findByIP("1.2.3.4"));
        assertNull(admins.findByIP("9.9.9.9"));
    }

    @Test
    void playerLimit(){
        int previous = admins.getPlayerLimit();
        try{
            admins.setPlayerLimit(11);
            assertEquals(11, admins.getPlayerLimit());
        }finally{
            admins.setPlayerLimit(previous);
        }
    }

    @Test
    void configTypesAndDefaults(){
        assertTrue(Config.all.size > 0);

        for(Config config : Config.all){
            assertNotNull(config.name);
            assertNotNull(config.description);
            assertNotNull(config.key);
            assertNotNull(config.defaultValue);
            //every config must be exactly one of the three supported types
            assertEquals(1, (config.isNum() ? 1 : 0) + (config.isBool() ? 1 : 0) + (config.isString() ? 1 : 0), "Bad config type: " + config.name);
            assertEquals(config.defaultValue, config.get());
            assertTrue(config.isDefault(), "Config " + config.name + " must be default in tests.");
        }
    }

    @Test
    void configSetAndReset(){
        try{
            assertTrue(Config.desc.isDefault());
            Config.desc.set("a new description");

            assertEquals("a new description", Config.desc.string());
            assertFalse(Config.desc.isDefault());
        }finally{
            Core.settings.remove(Config.desc.key);
        }
    }
}
