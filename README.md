# PlaceFPS

A client-side Minecraft mod that switches your whole settings profile (video, keybinds, packs, sound, target FPS) by itself, per server, world and dimension. It can also tell what kind of server you joined (PvP, survival, creative) and pick a profile for it.

**Download:** on [Modrinth](https://modrinth.com/mod/placefps). Fabric, Forge and NeoForge, Minecraft 1.20.1 to 26.3.

**Bugs and ideas:** [open an issue](https://github.com/ZeroCase569292/PlaceFPS/issues/new/choose).

## How it's built

- `core/`: all the logic (profiles, detection, optimizer, UI drawing). Plain Java, no Minecraft code, with unit tests.
- `platform/java/`: the Minecraft side, written once. Lines like `//#if MC >= 1.21.9` mark where versions differ, and `gradle-shared/preprocess.gradle` turns them into the right code for each version.
- `loader/fabric`, `loader/forge`, `loader/neoforge`: the small entry point for each loader.
- `targets/<loader>/versions/<mc>.properties`: one file per supported version.

Build one jar, for example Fabric 1.21.4:

```
cd targets/fabric
./gradlew build -Pmc=1.21.4
```

Every push builds all 35 jars on GitHub Actions. Each one is then started in the real game (headless, with [mc-runtime-test](https://github.com/headlesshq/mc-runtime-test)), where a built-in self-test drives the mod. On top of that, the full Fabric client test (34 checks) runs on 26.3.

## License

MIT. Icon from [Lucide](https://lucide.dev) (ISC).
