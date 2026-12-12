# Putting PlaceFPS on Modrinth

You sign in and click. Your Modrinth password and token never go through Claude.

## 1. Create the project (about 5 minutes)

1. Go to https://modrinth.com and sign in (GitHub login is easiest).
2. Click your profile picture (top right), then **Create a project**.
3. Fill in:
   - **Name:** `PlaceFPS`
   - **URL:** `placefps`
   - **Visibility:** Public
   - **Summary:** `Your settings, per server. Switches video, keybinds, packs and FPS settings by itself for every server, world and dimension, and detects PvP or survival servers for you.`
4. Click **Create project**.

## 2. Fill in the page

In your new project, open **Settings**:

- **General:**
  - **Icon:** upload `common-resources/assets/placefps/icon.png`
  - **Environment:** Client side **Required**, Server side **Unsupported**
- **Description:** paste everything from `modrinth/description.md`
- **Tags:**
  - Main category: **Optimization**
  - Additional: **Utility**, **Management**
- **Links:**
  - **Issues:** `https://github.com/ZeroCase569292/PlaceFPS/issues`
  - **Source:** `https://github.com/ZeroCase569292/PlaceFPS`
  - These links only work once the GitHub repo is public (see step 5).
- **License:** **MIT**

Under **Gallery**, upload these screenshots from the `screenshots/` folder. They come from the real game, taken during the automated test:

| File | Title |
|---|---|
| `0002_placefps-profiles.png` | Profiles |
| `0009_placefps-editor-optimizer.png` | Smart optimizer |
| `0005_placefps-tab-performance.png` | Performance tab |
| `0014_placefps-detect-pvp-toast.png` | Server detection |
| `0012_placefps-hud-graph.png` | HUD FPS graph |

Mark **Profiles** as featured.

## 3. Let GitHub upload the 35 files for you

1. On Modrinth: profile picture, then **Settings**, then **Personal access tokens**, then **Create a token**.
   - **Name:** `PlaceFPS publish`
   - **Scope:** tick only **Create versions**
   - **Expires:** 30 days is fine
   - Copy the token.
2. On GitHub: https://github.com/ZeroCase569292/PlaceFPS/settings/secrets/actions, then **New repository secret**.
   - **Name:** `MODRINTH_TOKEN`
   - **Secret:** paste the token, then save.
3. On the same page, open the **Variables** tab, then **New repository variable**.
   - **Name:** `MODRINTH_PROJECT_ID`
   - **Value:** your project ID. On your Modrinth project page, click the three dots, then **Copy ID**.
4. Go to https://github.com/ZeroCase569292/PlaceFPS/actions/workflows/publish.yml, then **Run workflow**.
   - **run_id:** the number at the end of the latest green "build" run's URL (Claude will give it to you)
   - **version_type:** `release`
   - Click **Run workflow**.

The workflow refuses to upload unless that build passed everything (35 builds plus 35 real-game tests). It uploads one version per loader and Minecraft version. Fabric files list Fabric API as a required dependency.

## 4. Submit for review

Back on Modrinth, your project page shows **Submit for review**. Click it. Review usually takes a few days. Your page already covers what the moderators check:

- A clear description of what the mod does
- The correct client/server sides
- A license, plus source and issue links that work
- Honest claims with no fake numbers
- Plain, readable code (no obfuscation)
- A correct icon license (Lucide ISC, credited)

## 5. Make the GitHub repo public

Needed so the Source and Issues links work. Go to GitHub repo **Settings**, then **General**, scroll to **Danger Zone**, then **Change visibility**, then **Public**. You can also ask Claude to do it.
