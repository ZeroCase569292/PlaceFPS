# PlaceFPS

Every time I hopped from Bed Wars to my survival world I had to redo my settings. Render distance down, PvP binds on, then all of it back again later. Got old fast, so I made this.

You set a profile up once and PlaceFPS swaps it in by itself when you join a server, load a world or change dimension.

## What's in it

**Profiles per place.** Link one to a server, a world, or just one dimension. Nether lagging? Give it its own lighter profile.

**Guesses the server type.** On a server you haven't set up yet, it looks at the scoreboard, tab list, boss bars and server name. Stuff like "BED WARS" or "Kills" means PvP, "SMP" or "Balance" means survival. It tells you in the corner what it picked and why. It can read those small-caps fonts servers love, too. You choose which profile each type gets, or just turn it off.

**What a profile saves:**
- render distance, graphics, particles, clouds, brightness, FOV, GUI scale, max FPS, vsync
- all your keybinds
- resource packs (only reloads when they're actually different)
- shaders on or off, if you use Iris
- chat size and all the volume sliders
- a target FPS it slowly works toward (render distance first, then entities, then particles)

**Optimizer.** Looks at your GPU, CPU, RAM and the FPS you're really getting, then picks settings. You see every change and can undo it. None of that info leaves your PC.

**FPS check.** After a switch it shows how it went, something like *Regular: 16 → 30 FPS*.

**Laptop mode.** Unplug and it flips to your battery profile, plug back in and it flips back. A desktop with no battery never triggers it.

**Lag spikes.** When your FPS really tanks it drops render distance for a bit and puts it back after. It won't bounce back and forth, and you can make it gentler or turn it off.

**Other bits:**
- comes with PvP, Regular, Pretty, Recording and Laptop profiles
- make your own, rename, copy, delete, or save what you've got right now
- backs up your original settings first, and there's an Undo button
- FPS graph in the menu, plus an optional little one on your HUD
- share a profile with a friend as a code
- warns you when keybinds clash
- J opens it, K swaps profiles (you can rebind both)

## Numbers

Tested on a GitHub test machine with no graphics card, same world, same spot:

| Settings | FPS |
|---|---|
| Minecraft defaults | 16 |
| PlaceFPS "Balanced" | 30 |

The mod itself takes about 0.08 ms a frame on 26.3 and stayed under 0.5 ms on every version tested. Your PC will give different numbers. It only picks settings and doesn't touch rendering, so it should be fine next to Sodium and mods like it, but I haven't tried that combo yet.

## Fair play

No macros, no autoclicker, nothing sketchy. It only changes options you could change yourself in the settings menu.

## Versions

Fabric, Forge and NeoForge, 1.20.1 to 26.3. Every file got launched in the real game before it went up here. Fabric needs Fabric API. Iris is optional.

Not tested yet: Iris shaders switching on and off, and a real laptop getting unplugged. If you try either, let me know how it goes.

Your settings live in `config/placefps.json`, and the same file works on every loader.

## Bugs and ideas

Post them on [GitHub Issues](https://github.com/ZeroCase569292/PlaceFPS/issues). If it guesses a server wrong, send me the IP and what kind of server it is and I'll add it.

---

Icon: "gauge" from [Lucide](https://lucide.dev) (ISC license). PlaceFPS is MIT licensed, source on [GitHub](https://github.com/ZeroCase569292/PlaceFPS).
