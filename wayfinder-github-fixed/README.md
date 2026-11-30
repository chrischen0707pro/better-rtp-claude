# Wayfinder — Fabric 26.2

A server-authoritative teleport utility mod for Minecraft Java Edition 26.2.

## Features

- **Random teleport:** `/rtp` in your current dimension, or `/rtp minecraft:overworld`, `/rtp minecraft:the_nether`, `/rtp minecraft:the_end`.
- **Dimension GUI:** press **R** in-game and choose Overworld, Nether, or The End.
- **No RTP cooldown:** there is no cooldown timer. RTP checks up to 64 generated locations for a safe landing spot and reports a failure instead of forcing an unsafe landing.
- **Homes:** `/sethome [name]`, `/home [name]`, `/homes`, `/delhome <name>`.
- **Named personal spots:** `/setspot <name>`, `/spot <name>`, `/spots`, `/delspot <name>`.
- **Player teleport requests:** `/tpa <player>` asks to teleport to them; `/tpahere <player>` asks them to come to you; the recipient uses `/tpaccept` or `/tpdeny`. Requests expire after 60 seconds.
- **Spawn:** an operator can use `/setspawn`; everyone can use `/spawn`. Before a custom spawn is set, `/spawn` uses the world's normal Overworld spawn.

Saved homes, spots, and custom spawn are stored in `wayfinder-data.json` in the world folder. Pending player requests are temporary and are cleared when the server restarts.

## Requirements

- Minecraft Java **26.2**
- Fabric Loader **0.20.1 or newer**
- Fabric API **0.161.0+26.2**
- Java **25 or newer**

The 26.x Minecraft line is unobfuscated, so this project uses the current Fabric Loom plugin and does not declare Yarn mappings.

## Compile on GitHub (recommended)

The repository includes a GitHub Actions workflow at `.github/workflows/build.yml`. It builds the mod automatically whenever you push a commit or open a pull request, and it can also be started manually.

1. Create a new repository on GitHub.
2. Upload or push the **contents of this project folder** into the repository. Make sure `.github/workflows/build.yml` is at the repository root under `.github/workflows/` (not buried in another folder).
3. Open the repository's **Actions** tab. Select **Build Wayfinder Mod**.
4. After a push, wait for the build run to finish. To start one manually, choose **Run workflow**.
5. Open the completed run and find **Artifacts** near the bottom. Download **`wayfinder-mod-jar`**.
6. Open the downloaded artifact ZIP. It contains the installable `wayfinder-1.0.0.jar`. Put that JAR in your Minecraft `mods` folder.

The workflow installs Java 25 and Gradle 9.9.3 or newer (the GitHub Actions workflow installs it automatically) itself, finds the Gradle project even if it is inside a subfolder, and uploads only the installable mod JAR (not the separate `-sources.jar`).

## Build on Windows

1. Install a **JDK 25** (not just Java 21).
2. Open this folder in File Explorer.
3. Shift-right-click inside the folder and choose **Open in Terminal**.
4. Run:

   ```bat
   .\gradlew.bat build
   ```

5. The mod jar will be created at:

   `build\libs\wayfinder-1.0.0.jar`

The included `gradlew.bat` downloads Gradle 9.9.3 or newer (the GitHub Actions workflow installs it automatically) on first use, so a separate Gradle installation is not needed. Gradle will also download Minecraft/Fabric dependencies on the first build, so the first build requires internet access.

## Build verification status

This package contains the complete source project, not a prebuilt mod jar. The GitHub Actions workflow is configured to compile it with Java 25 and Gradle 9.9.3 or newer (the GitHub Actions workflow installs it automatically) and upload the installable JAR. The source has not been compiled in this workspace, so the first GitHub Actions run is the build verification.

## Install

Install Fabric Loader and Fabric API for Minecraft 26.2, then place `wayfinder-1.0.0.jar` in the instance's `mods` folder. For multiplayer, install the mod on the **server**; clients also need it for the R-key dimension GUI. Commands and teleport logic run on the server.

## Notes

- This mod cannot bypass server permissions, region protections, dimension restrictions, or another mod's teleport rules.
- Custom modded dimensions can be targeted with `/rtp namespace:dimension_path`. The GUI lists the three vanilla dimensions.
- RTP must generate chunks and may take a moment, depending on server performance. It makes a best effort to find a safe landing spot; no random teleport can be guaranteed to succeed in every world or dimension.


## Build troubleshooting (26.2)

The GitHub Actions workflow uses Java 25 and Gradle 9.9.3. It disables Gradle's configuration cache because the generated `fabric.mod.json` resource expansion is not configuration-cache compatible. The source uses the 26.2 Mojang-mapped API names for player levels, dimension identifiers, world spawn data, and command permissions.

After pushing the project to GitHub, open **Actions**, run **Build Wayfinder Mod**, and download the `wayfinder-mod-jar` artifact from a successful run.
