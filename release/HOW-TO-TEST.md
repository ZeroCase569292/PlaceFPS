# PlaceFPS 1.0.0 for Fabric 26.3: how to try it

## Install
1. Install **Fabric Loader 0.20.1 or newer** for Minecraft **26.3** (fabricmc.net/use).
2. Put these two files in your `.minecraft/mods` folder:
   - `placefps-1.0.0+fabric-26.3.jar` (this mod)
   - **Fabric API 0.169.0+26.3 or newer** (required, from Modrinth)
3. Iris is optional. Without it, the shader option is simply hidden.

Before changing anything, PlaceFPS saves your original settings to `config/placefps-backup.json`.
To get them back: Settings tab, then "Restore original settings".

## Things to try

Tip: play for about a minute first, so the optimizer can use your real FPS as well as your specs.

| What | How |
|---|---|
| Open the screen | Press **J** (you can change it in Controls, under the PlaceFPS category) |
| Swap PvP / Regular | Press **K** |
| Auto-switch | Join a world. Open This place, then "Use <profile> here". Leave and rejoin: you get the toast and the settings switch |
| Custom profile | Profiles, then "Save current", type a name, pick "Optimize for my PC: <style>" or "Keep my settings", then Create |
| Smart optimizer | Open any profile: the card at the top shows your PC score. Pick a style, press Optimize, then "Save and apply". The Performance tab has the same card with "Optimize + apply". Revert undoes it |
| Server-type detect | Join a server you never set a profile for. It reads the server name, MOTD and sidebar scoreboard, then switches (PvP -> PvP, Survival -> Regular, Creative -> Pretty) and says why in the top-right corner. Change it in Settings |
| Laptop battery | Unplug the charger: switches to Laptop / Battery. Plug it back in: switches back. Settings > Laptop battery |
| FPS proof | About 15 s after you switch profiles while playing, the corner shows your measured FPS before and after |
| Edit keybinds per profile | Profiles, click a card, then "Edit keybinds" |
| FPS graph | Performance tab. Turn on "FPS graph on HUD" for the small corner graph |
| Undo | The Undo button at the bottom left |
| Share | The share icon on a card copies a code. Import pastes it |

If anything breaks, send me `logs/latest.log` (lines with `PlaceFPS`) and `config/placefps.json`.
