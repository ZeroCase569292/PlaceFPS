package dev.placefps.core;

import dev.placefps.core.ServerDetector.Kind;
import dev.placefps.core.ServerDetector.Signals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DetectAndBatteryTest {
    @TempDir
    Path dir;

    static Signals sig(String address, String motd, String sideTitle, String... lines) {
        Signals s = new Signals();
        s.address = address;
        s.motd = motd;
        s.sidebarTitle = sideTitle;
        s.sidebarLines = new java.util.ArrayList<>(List.of(lines));
        s.gameMode = "survival";
        return s;
    }

    @Test
    void guessesCommonServerKinds() {
        assertEquals(Kind.PVP, ServerDetector.guess(sig("play.example.net", "", "§e§lBED WARS", "Final Kills: 2", "Beds Broken: 0")).kind);
        assertEquals(Kind.PVP, ServerDetector.guess(sig("eu.minemen.club", "Practice PvP", "")).kind);
        assertEquals(Kind.SURVIVAL, ServerDetector.guess(sig("mc.coolsmp.net", "A friendly Survival SMP", "")).kind);
        assertEquals(Kind.SURVIVAL, ServerDetector.guess(sig("x.net", "", "SKYBLOCK", "Purse: 1,203")).kind);
        assertEquals(Kind.CREATIVE, ServerDetector.guess(sig("build.example.org", "Creative plots", "")).kind);
        Signals creative = sig("", "", "");
        creative.gameMode = "creative";
        assertEquals(Kind.CREATIVE, ServerDetector.guess(creative).kind);
    }

    @Test
    void survivalGamesIsPvpNotSurvivalAndUnclearStaysUnknown() {
        assertEquals(Kind.PVP, ServerDetector.guess(sig("", "Survival Games", "")).kind);
        assertEquals(Kind.UNKNOWN, ServerDetector.guess(sig("play.example.net", "Welcome!", "")).kind);
        assertEquals(Kind.UNKNOWN, ServerDetector.guess(sig("", "", "")).kind);
    }

    @Test
    void scoreboardBeatsMotdOnNetworks() {
        // A network MOTD says survival, but you are inside a Bed Wars game right now.
        assertEquals(Kind.PVP, ServerDetector.guess(sig("", "Survival, SkyBlock and more", "BED WARS", "Final Kills: 0", "Kills: 3")).kind);
    }

    @Test
    void joinDetectsAndSwitchesWithReason() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = PlaceFps.init(p);
        p.signals = sig("eu.minemen.club", "Practice PvP | Ranked", "");
        m.onJoin(new Place(Place.Kind.SERVER, "eu.minemen.club", null));
        assertEquals("pvp", m.config.activeProfile);
        assertTrue(m.toastText.startsWith("Detected PvP server"), m.toastText);
    }

    @Test
    void ownBindingBeatsDetection() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = PlaceFps.init(p);
        m.bind("server:eu.minemen.club", m.config.profile("pretty"));
        p.signals = sig("eu.minemen.club", "Practice PvP", "");
        m.onJoin(new Place(Place.Kind.SERVER, "eu.minemen.club", null));
        assertEquals("pretty", m.config.activeProfile);
    }

    @Test
    void followsLobbyToGameWithoutFlipping() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = PlaceFps.init(p);
        p.signals = sig("play.network.net", "", "SKYBLOCK", "Purse: 10");
        m.onJoin(new Place(Place.Kind.SERVER, "play.network.net", null));
        assertEquals("regular", m.config.activeProfile);
        long t = System.nanoTime() + 60 * LiveTuning.SEC;
        p.signals = sig("play.network.net", "", "BED WARS", "Final Kills: 0");
        m.detectNow(t);
        assertEquals("regular", m.config.activeProfile, "one reading is not enough");
        m.detectNow(t + 5 * LiveTuning.SEC);
        assertEquals("pvp", m.config.activeProfile);
        // a quick flip back within 30 s is ignored
        p.signals = sig("play.network.net", "", "SKYBLOCK", "Purse: 10");
        m.detectNow(t + 10 * LiveTuning.SEC);
        m.detectNow(t + 15 * LiveTuning.SEC);
        assertEquals("pvp", m.config.activeProfile);
        m.detectNow(t + 40 * LiveTuning.SEC);
        assertEquals("regular", m.config.activeProfile);
    }

    @Test
    void unplugSwitchesToBatteryAndPlugInSwitchesBack() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = PlaceFps.init(p);
        m.bind("server:a.net", m.config.profile("pvp"));
        m.power = new PlaceFps.Power(true, true, 80);
        m.onJoin(new Place(Place.Kind.SERVER, "a.net", null));
        assertEquals("pvp", m.config.activeProfile);
        m.onTick();
        assertEquals("pvp", m.config.activeProfile);
        m.power = new PlaceFps.Power(true, false, 79);
        m.onTick();
        assertEquals("battery", m.config.activeProfile);
        assertTrue(m.toastText.startsWith("Unplugged"), m.toastText);
        m.power = new PlaceFps.Power(true, true, 79);
        m.onTick();
        assertEquals("pvp", m.config.activeProfile);
        assertTrue(m.toastText.startsWith("Plugged in"));
    }

    @Test
    void desktopWithoutBatteryNeverSwitchesAndSettingCanTurnItOff() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = PlaceFps.init(p);
        m.applyProfile(m.config.profile("regular"), false, "test");
        m.power = new PlaceFps.Power(false, true, 0);
        m.onTick();
        assertEquals("regular", m.config.activeProfile);
        m.config.battery.enabled = false;
        m.power = new PlaceFps.Power(true, false, 50);
        m.onTick();
        assertEquals("regular", m.config.activeProfile);
    }
}
