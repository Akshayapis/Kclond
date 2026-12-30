# Shadow Strike: Battle Survival

Original native Android battle-survival shooter built with Java, a custom OpenGL ES 3.0 renderer, Gradle, and Android SDK. The repository also retains its earlier web preview files; the Android app is in `app/`.

## Offline game

- Interactive 3D lobby with 12 selectable operatives, five outfits, weapon skins, weapon preview, map/mode selection, inventory, graphics, sound, sensitivity, and HUD settings.
- Procedural 3 km × 3 km world with city, military base, airport, villages, factories, warehouses, roads, river, bridges, forests, mountains, watchtowers, loot, weather, and day/night cycle.
- Offline match with 30 AI opponents, detection, searching, cover, looting, weapon switching, AI-vs-AI combat, three difficulty tiers, win/loss, and return to lobby.
- 15 functional weapon configurations with hitscan/headshot detection, recoil, scopes, reloads, ammo, pickups, switching, grenades, and procedural sounds.
- Six drivable vehicle types with acceleration, steering, braking, collision, health, enter/exit, and vehicle camera.
- Native touch controls: movement joystick, camera drag, fire/aim, jump, crouch, reload, swap, grenade, and vehicle controls.
- Custom OpenGL ES 3.0 rendering with chunked terrain LOD, articulated procedural models, a verified CC0 textured motorcycle, depth-map shadows, fog, rain, sky, water, and effects. Low/medium/high graphics modes are available.

No reference-game assets or proprietary code are used. The single bundled third-party model and its license are documented in `THIRD_PARTY_ASSETS.md`; procedural fallbacks cover every other model.

## Build

Requirements: JDK 17, Android SDK 35, and Gradle 8.7 (the wrapper is included).

```bash
./gradlew testDebugUnitTest assembleDebug bundleDebug
```

Outputs:

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/bundle/debug/app-debug.aab`

The app requests OpenGL ES 3.0 and does **not** request internet permission. Install the APK on an Android 6.0+ device with OpenGL ES 3.0 support, or upload the AAB to an Android app store using the normal signing process.

## CI / releases

`.github/workflows/android-build.yml` runs on pushes to `main`, pull requests, manual dispatch, and `v*` tags. It installs JDK 17 and Android SDK 35, runs tests, builds APK/AAB, and uploads artifacts. Pushing a `v*` tag also creates a GitHub release containing both files.

## Verification status

The test suite contains 17 JVM tests covering deterministic world generation, all 15 weapon configurations, reloads, all 6 vehicles, pickups, grenades, AI firing, trigger semantics, world collision, state transitions, matrix math, and camera collision/framing. CI is configured to run the suite and assemble both APK and AAB files; tagged builds also upload named release assets.

Device rendering, shader compilation on a physical GPU, and touch input still require an Android device or emulator for final on-device certification; a successful host-side build is not represented as an on-device gameplay certification. CI produces debug-signed, installable APK files. The AAB is generated for store workflows; use the appropriate release signing configuration before public store submission.
