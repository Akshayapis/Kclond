# Third-party assets and licenses

## Game content

The characters, weapons, terrain, buildings, vegetation, sky, particles, audio, UI, and most vehicle models in **Shadow Strike: Battle Survival** are original and generated procedurally by the project source code. No assets or source code were extracted from Battleground Survival Shooter, Hunter Assassin, or another proprietary game.

One optional textured model is bundled:

- **Kenney — Starter Kit Racing / vehicle-motorcycle.glb**
  - Source: https://github.com/KenneyNL/Starter-Kit-Racing
  - Verified source revision: `2f2e5f2646dda89cb21d4e8539bab60c6e955dc8`
  - Model: `models/vehicle-motorcycle.glb` (Git blob `f0d7dc0bc81b885393bd1350eaf95b2b304e1766`)
  - Texture: `models/Textures/colormap.png` (Git blob `3450571406e10d758b4dad6b32c43f61caecfc9b`)
  - License: CC0 for the included 3D models and assets; the repository's MIT notice is included at `app/src/main/assets/licenses/kenney-starter-kit-racing-readme.md`.
  - The app bundles a converted KCM copy and the same 512×512 texture pixels. The source and converted model have matching part counts, indices, and UV complement; the texture pixels were compared directly. The model is used only for the motorcycle slot; the other vehicle slots retain their procedural models unless a separately reviewed asset is added.

No tree model or texture from an unverified mirror is included in the Android package. Procedural trees and vehicle fallbacks remain available, and missing optional models are handled without disabling gameplay.

The Android framework, Gradle, Android Gradle Plugin, and build tools remain subject to their respective licenses; they are build tools rather than game assets.

## Offline operation

The Android manifest does not request the INTERNET permission. Game content, AI, physics, procedural audio, and match state are local to the installed app.
