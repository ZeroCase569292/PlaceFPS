package dev.placefps.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlaceFpsTest {
    @TempDir
    Path dir;

    private PlaceFps start(FakePlatform p) {
        return PlaceFps.init(p);
    }

    @Test
    void firstRunBacksUpSettingsAndCreatesFiveBuiltInProfiles() throws Exception {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        assertTrue(Files.exists(dir.resolve("placefps-backup.json")), "backup made before any change");
        assertTrue(Files.exists(dir.resolve("placefps.json")));
        assertEquals(0, p.applyCount, "first run must not change any setting");
        List<String> ids = m.config.profiles.stream().map(x -> x.id).toList();
        assertEquals(List.of("pvp", "regular", "pretty", "recording", "battery"), ids);
        assertFalse(m.config.optimizer.report.isEmpty(), "optimizer explains what it picked");
        Settings backup = Config.loadSettings(dir.resolve("placefps-backup.json"));
        assertEquals(12, backup.renderDistance);
        assertEquals("key.keyboard.space", backup.keybinds.get("key.jump"));
    }

    @Test
    void autoSwitchOnJoinUsesServerBindingAndShowsToast() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        Profile pvp = m.config.profile("pvp");
        pvp.settings.keybinds.put("key.drop", "key.keyboard.g");
        pvp.settings.renderDistance = 6;
        m.bind("server:pvp.example.net", pvp);

        m.onJoin(new Place(Place.Kind.SERVER, Place.normalizeServer("PVP.example.net:25565"), null));
        assertEquals("pvp", m.config.activeProfile);
        assertEquals(6, p.game.renderDistance);
        assertEquals("key.keyboard.g", p.game.keybinds.get("key.drop"));
        assertEquals("PvP", m.toastTitle);
        assertTrue(m.toastStart != -1);
    }

    @Test
    void worldAndServerUseDifferentProfilesAndSwitchBackOnRejoin() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        Profile pvp = m.config.profile("pvp");
        Profile regular = m.config.profile("regular");
        pvp.settings.renderDistance = 6;
        pvp.settings.keybinds.put("key.drop", "key.keyboard.g");
        regular.settings.renderDistance = 14;
        regular.settings.keybinds.put("key.drop", "key.keyboard.q");
        m.bind("server:pvp.example.net", pvp);
        m.bind("world:My Survival", regular);

        Place server = new Place(Place.Kind.SERVER, "pvp.example.net", null);
        Place world = new Place(Place.Kind.WORLD, "My Survival", null);
        m.onJoin(server);
        assertEquals(6, p.game.renderDistance);
        m.onLeave();
        m.onJoin(world);
        assertEquals(14, p.game.renderDistance);
        assertEquals("key.keyboard.q", p.game.keybinds.get("key.drop"));
        m.onLeave();
        m.onJoin(server);
        assertEquals(6, p.game.renderDistance);
        assertEquals("key.keyboard.g", p.game.keybinds.get("key.drop"));
    }

    @Test
    void dimensionBindingBeatsPlaceBindingAndAnyDimensionIsLast() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        m.bind("world:W", m.config.profile("regular"));
        m.bind("world:W|dim:minecraft:the_nether", m.config.profile("battery"));
        m.bind("dim:minecraft:the_end", m.config.profile("pretty"));
        m.onJoin(new Place(Place.Kind.WORLD, "W", null));
        m.onDimension("minecraft:overworld");
        assertEquals("regular", m.config.activeProfile);
        m.onDimension("minecraft:the_nether");
        assertEquals("battery", m.config.activeProfile);
        m.onDimension("minecraft:the_end");
        assertEquals("regular", m.config.activeProfile, "place binding beats 'dimension everywhere'");
        m.onLeave();
        m.onJoin(new Place(Place.Kind.WORLD, "Other", null));
        m.onDimension("minecraft:the_end");
        assertEquals("pretty", m.config.activeProfile);
    }

    @Test
    void undoRestoresPreviousSettings() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        Profile pvp = m.config.profile("pvp");
        pvp.settings.renderDistance = 5;
        m.applyProfile(pvp, false, "");
        assertEquals(5, p.game.renderDistance);
        assertTrue(m.canUndo());
        assertTrue(m.undo());
        assertEquals(12, p.game.renderDistance);
        assertEquals("", m.config.activeProfile);
        assertFalse(m.canUndo());
    }

    @Test
    void restoreOriginalUsesFirstBackupEvenAfterManySwitches() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        m.applyProfile(m.config.profile("pvp"), false, "");
        m.applyProfile(m.config.profile("pretty"), false, "");
        m.applyProfile(m.config.profile("battery"), false, "");
        assertTrue(m.restoreOriginal());
        assertEquals(12, p.game.renderDistance);
        assertEquals(120, p.game.maxFps);
        assertEquals(Boolean.TRUE, p.game.vsync);
    }

    @Test
    void swapHotkeyTogglesBetweenTwoProfiles() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        m.swapHotkey();
        assertEquals("pvp", m.config.activeProfile);
        m.swapHotkey();
        assertEquals("regular", m.config.activeProfile);
        m.swapHotkey();
        assertEquals("pvp", m.config.activeProfile);
    }

    @Test
    void customProfilesCreateDuplicateDeleteAndBuiltInsCannotBeDeleted() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        p.game.renderDistance = 20;
        Profile mine = m.saveCurrentAsProfile("Mine");
        assertEquals(20, mine.settings.renderDistance);
        Profile copy = m.duplicate(mine);
        assertNotEquals(mine.id, copy.id);
        assertEquals("Mine copy", copy.name);
        m.bind("server:x", copy);
        assertTrue(m.delete(copy));
        assertNull(m.config.profile(copy.id));
        assertFalse(m.config.bindings.containsKey("server:x"), "bindings to deleted profile are removed");
        assertFalse(m.delete(m.config.profile("pvp")));
        assertNotNull(m.config.profile("pvp"));
    }

    @Test
    void configSurvivesRestartInSameFormat() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        Profile mine = m.saveCurrentAsProfile("Saved");
        m.bind("world:W", mine);
        m.config.lagSaver.strength = 2;
        m.save();
        PlaceFps again = PlaceFps.init(new FakePlatform(dir));
        assertNotNull(again.config.profile(mine.id));
        assertEquals(mine.id, again.config.bindings.get("world:W"));
        assertEquals(2, again.config.lagSaver.strength);
        assertEquals(6, again.config.profiles.size());
    }

    @Test
    void shareCodeRoundTripCreatesNewCustomProfile() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        Profile pvp = m.config.profile("pvp");
        pvp.settings.keybinds.put("key.drop", "key.keyboard.g");
        String code = ShareCodes.export(pvp);
        assertTrue(code.startsWith("PFPS1."));
        Profile imported = m.importProfile(code);
        assertFalse(imported.builtIn);
        assertNotEquals("pvp", imported.id);
        assertEquals("PvP 2", imported.name);
        assertEquals("key.keyboard.g", imported.settings.keybinds.get("key.drop"));
        assertThrows(IllegalArgumentException.class, () -> m.importProfile("hello"));
        assertThrows(IllegalArgumentException.class, () -> m.importProfile("PFPS1.!!!!"));
        assertThrows(IllegalArgumentException.class, () -> m.importProfile("PFPS1.AAAA"));
    }

    @Test
    void shadersOnlyTouchedWhenIrisInstalled() {
        FakePlatform p = new FakePlatform(dir);
        PlaceFps m = start(p);
        Profile pretty = m.config.profile("pretty");
        assertEquals(Boolean.TRUE, pretty.settings.shadersEnabled);
        m.applyProfile(pretty, false, "");
        assertNull(p.game.shadersEnabled, "no Iris: shaders setting never applied");
    }
}
