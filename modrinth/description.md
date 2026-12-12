# PlaceFPS

**Your settings, per place. Automatically.**

PlaceFPS remembers a full settings profile for every server, singleplayer world and dimension, and switches to it the moment you join. PvP server? Low render distance, competitive keybinds, quiet music. Your survival world? Pretty settings. Unplugged your laptop? Battery profile. You never open the video settings again.

Client-side only. Works on any server. Does not send anything anywhere.

---

## What a profile covers

- Target FPS, with gentle auto-tuning (render distance first, then entity distance, then particles; small steps, never every tick)
- Video settings: render distance, entity distance, graphics, clouds, particles, brightness, FOV, GUI scale, max FPS, VSync
- **All keybinds**
- Resource packs (only reloads when the packs really differ)
- Shaders on/off, only if Iris is installed
- Chat scale and every sound volume slider

## Features

- **Auto-switch per place:** bind a profile to a server, a world, or one dimension (for example, the Nether only)
- **Server type detection:** reads the server's scoreboard, name and MOTD. "BED WARS" or "Kills" means PvP, "SMP" or "Balance" means survival. It switches profiles and shows a small note in the corner explaining why. Can be turned off, and you choose which profile each type uses.
- **Laptop battery detection:** switches to your battery profile when you unplug and switches back when you plug in
- **Smart optimizer:** looks at your GPU, CPU, memory and the FPS you really get, then sets up a profile for your PC (Competitive, Balanced, Quality, Recording or Battery). It shows every change it made and why, and you can revert it. It runs locally and never sends your specs anywhere.
- **Before/after FPS:** after a switch, PlaceFPS measures and shows, for example, "Regular: 16 -> 28 FPS (+81%)"
- **Lag-spike saver:** briefly lowers render distance during a real FPS drop, then restores it. No flip-flopping. Adjustable strength, and it can be turned off.
- **5 ready profiles:** PvP, Regular, Pretty, Recording, Laptop/Battery. You can create, rename, duplicate and delete profiles, or save your current settings as a profile in one click.
- **Backup + one-click Undo:** your original settings are backed up before PlaceFPS changes anything
- **Live FPS graph** in the menu, plus an optional small HUD graph
- **Share codes:** copy a profile as text and paste it to a friend
- **Keybind conflict warning**
- **Hotkeys:** J opens PlaceFPS, K swaps between two profiles. Both can be rebound in Controls.
- The same `config/placefps.json` works on Fabric, Forge and NeoForge

## Measured, not promised

The FPS numbers below come from the automated in-game test on a GitHub Actions machine with **no graphics card** (software rendering), at the same spot in the same world:

| | FPS |
|---|---|
| Minecraft default video settings | 16 |
| PlaceFPS "Balanced" profile from the smart optimizer | 30 (+89%) |
| PlaceFPS's own cost per frame | 0.08 ms |

Your numbers depend on your PC. PlaceFPS gets its boost by choosing settings that fit your hardware. It does not replace rendering optimization mods like Sodium; it works alongside them.

## What it does NOT do

No macros, no autoclicking, no cheats, no automation of gameplay. It only changes your own options, the same ones you could change by hand in the settings menu. It is safe on servers that ban unfair advantages.

## Compatibility

- Fabric (needs Fabric API), Forge and NeoForge
- Minecraft 1.20.1 to 26.3 (see each file for its exact version)
- Iris: optional, only needed for the shader toggle

## Credits

Icon: the "gauge" icon from [Lucide](https://lucide.dev) (ISC license).
License: MIT. Source: https://github.com/ZeroCase569292/PlaceFPS
