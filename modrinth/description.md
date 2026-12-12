# PlaceFPS

I got tired of changing my settings every time I switched servers. Low render distance and my PvP keybinds for Bed Wars, nice graphics for my survival world, then back again. PlaceFPS does that for you.

You set up a profile once, and it switches by itself when you join a server, open a world or go to another dimension.

## What it does

**Switches by place.** Tie a profile to a server, a singleplayer world, or a single dimension. Want the Nether to run lighter than the Overworld? Done.

**Figures out the server type.** Join a server you've never set up and PlaceFPS reads what's on screen: the scoreboard, tab list, boss bars and server name. "BED WARS" or "Kills" means PvP, "SMP" or "Balance" means survival. It switches and tells you why in the corner, like *Detected PvP server: scoreboard says "BED WARS"*. It even reads the fancy small-caps fonts a lot of servers use. You pick which profile each type gets, or turn it off.

**A profile is your whole setup:**
- Render distance, graphics, particles, clouds, brightness, FOV, GUI scale, max FPS, VSync
- **All your keybinds**
- Resource packs (it only reloads if the packs actually change)
- Shaders on or off, if you have Iris
- Chat size and every volume slider
- A target FPS it gently holds (render distance first, then entities, then particles)

**Sets up profiles for your PC.** The optimizer looks at your graphics card, CPU, RAM and the FPS you really get, then picks settings. It shows every change and why, and you can undo it. Nothing about your PC leaves your computer.

**Shows you if it helped.** After a switch it measures and shows something like *Regular: 16 -> 28 FPS (+81%)*.

**Laptop mode.** Unplug and it moves to your battery profile, plug back in and it goes back. A desktop PC with no battery is never treated as on battery.

**Lag-spike saver.** During a real FPS drop it lowers render distance for a bit, then puts it back. It won't flicker back and forth, and you can make it gentler or turn it off.

**The small stuff:**
- 5 profiles ready to go: PvP, Regular, Pretty, Recording, Laptop
- Make your own, rename, copy, delete, or save your current settings in one click
- Your original settings are backed up before anything changes, plus a one-click Undo
- FPS graph in the menu, and an optional small one on your HUD
- Share a profile with a friend as a code
- Warns you about keybind conflicts
- **J** opens it, **K** swaps between two profiles (you can rebind both)

## Real numbers

I tested on a GitHub test machine with **no graphics card at all**, same world, same spot:

| Settings | FPS |
|---|---|
| Minecraft's defaults | 16 |
| PlaceFPS "Balanced" | 30 |

PlaceFPS itself is light: 0.08 ms per frame on 26.3, and under 0.5 ms on every version tested. Your results depend on your PC. PlaceFPS doesn't change how Minecraft renders, it picks better settings for your hardware, so it should sit fine next to Sodium and other performance mods. I haven't tested that combo yet, though.

## Fair play

No macros, no autoclicker, no cheats. It only changes your own options, the same ones you could change yourself in the settings menu. It gives you nothing a normal player couldn't set by hand.

## Versions

Fabric, Forge and NeoForge, Minecraft 1.20.1 to 26.3. Every file is tested by starting the real game with that loader and version. The Fabric version needs Fabric API. Iris is optional.

Not tested yet: switching Iris shaders on and off, and a real laptop being unplugged. If you try either, let me know how it goes.

Your settings are saved in `config/placefps.json`. The same file works on every loader, so you can copy it between setups.

## Found a bug? Got an idea?

Report it on [GitHub Issues](https://github.com/ZeroCase569292/PlaceFPS/issues). If a server gets detected wrong, tell me the address and what kind of server it is, and I'll teach PlaceFPS about it.

---

Icon: "gauge" from [Lucide](https://lucide.dev) (ISC license). PlaceFPS is MIT licensed, source on [GitHub](https://github.com/ZeroCase569292/PlaceFPS).
