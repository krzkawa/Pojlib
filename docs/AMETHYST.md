# The Amethyst engine

Pojlib runs Minecraft with the engine of [Amethyst-Android](https://github.com/AngelAuraMC/Amethyst-Android),
the maintained successor of PojavLauncher. This page is about how the two fit together, and how to update it.

## What comes from where

| Part | Source | Where |
| --- | --- | --- |
| Input, GLFW and JVM startup (`libpojavexec`) | Amethyst, with a small patch | `src/main/jni/amethyst` |
| LWJGL 3.3.3 and 3.4.1, MobileGlues, OpenAL, SPIRV-Cross | Amethyst's binaries | downloaded by the build, see `engine.lock` |
| Java 21 and 25 | [angelauramc-openjdk-build](https://github.com/AngelAuraMC/angelauramc-openjdk-build) | downloaded on the headset |
| Rendering without a window, OpenXR handles (`libvloader`, `libqcxr`) | QuestCraft | `src/main/jni/questcraft` |
| Return to Unity when the game exits | QuestCraft | `jre_bridge` and `src/main/jni/questcraft` |
| Version selection, installation, launch arguments | QuestCraft | `src/main/java/pojlib/engine` |

Unity only uses `pojlib.API`, `pojlib.UnityPlayerActivity` and the instance fields. Those kept their names and
signatures, so the engine can change without the Unity project noticing.

## How a launch works

1. `API.prelaunch` calls `GameInstaller`, which installs what is missing and stores the Java version, LWJGL
   version and JVM arguments in the instance. Instances of older versions of QuestCraft are migrated here.
2. `JREUtils` sets the environment, installs the Java runtime when needed and loads it.
3. `LaunchCommand` builds the command line, and Amethyst's `VMLauncher` starts the JVM in Unity's process.
4. Minecraft creates its "window". There is no Android surface in VR, so `egl_bridge.c` picks `xr_bridge.c`, which
   makes an OpenGL ES 3 context without a surface. `glfwSwapBuffers` does nothing.
5. Vivecraft gets that context through `VLoader`, and gives OpenXR the frames for both eyes.

## Decisions

- **Amethyst's sources are copied, not a dependency.** Amethyst is an app and doesn't publish its engine as a
  library. The copy has as few changes as possible, all marked with `QuestCraft:`.
- **LWJGL is chosen per version.** Amethyst's LWJGL has to match the natives, so Minecraft's own LWJGL libraries are
  left out. Versions up to 1.21.11 use 3.3.3, 26.1 and later use 3.4.1.
- **Java 17 isn't used.** Minecraft 1.19 and 1.20 run on Java 21, as they did in QuestCraft before. It has the
  generational ZGC, whose short pauses matter for VR. Java 25 also uses compact object headers to save memory.
- **JNA natives are downloaded per version.** JNA refuses natives of another version, and QuestCraft shipped only one.
- **commons-compress stays at 1.24.0.** The D8 of Android Gradle Plugin 7.4.2, which Unity 2022.3 uses, crashes on
  1.25.0, and on the commons-lang3 that 1.26 needs.
- **Left out of Amethyst:** SDL, Turnip and the other renderers, MioLibPatcher, and the direct gamepad mode.
  QuestCraft has its own input and only needs MobileGlues.

## Updating

1. Copy the new sources over `src/main/jni/amethyst`, then apply the changes again:
   `patch -p1 -d src/main/jni/amethyst < src/main/jni/questcraft/amethyst.patch`
2. Set `amethystCommit` in `gradle.properties` and write the new hashes to `engine.lock`.
3. Build, run the tests and check that no native method lost its implementation:
   ```
   ./gradlew testDebugUnitTest assembleRelease
   tools/check_jni.py build/outputs/aar/Pojlib-release.aar [vivecraft.jar ...]
   ```
4. Add the metadata of new Minecraft versions to `src/test/resources/versions`. `SupportedVersionsTest` fails for
   a version in `supportedVersions.json` that the engine has no parts for.

The build needs JDK 17 and NDK 27.3.13750724, and `git lfs pull` for the libraries in `src/main/jniLibs` and
`src/main/jni`.
