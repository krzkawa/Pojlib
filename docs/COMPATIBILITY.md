# Compatibility

"Engine ready" means that automated tests resolve the runtime, LWJGL, libraries and arguments from Mojang's real
metadata. **Only 1.21.11 has been played in VR on a headset with this engine.** On a Quest 3 (Android 14), in Minecraft's demo mode with
Fabric and QuestCraft's default mods, it loaded in 44 seconds, switched from the lobby to Vivecraft and ran a world for 8 minutes at mostly 72 of
72 frames per second, after about 45 seconds of stutter (down to 9). Quitting saved the world and went back to the lobby. Longer sessions, multiplayer, signing in and the other versions haven't been tested.
Simple Voice Chat's codecs and the narrator work on emulated Android, and weren't tried on a headset yet. In 1.19.4, 1.20.4
and 1.20.6 voice chat uses its slower Java codec, without noise suppression.

| Minecraft | Asks for Java / LWJGL | Runs with | Vivecraft for QuestCraft | Status |
| --- | --- | --- | --- | --- |
| 1.19.2, 1.19.4, 1.20.1, 1.20.4 | 17 / 3.3.1 or 3.3.2 | Java 21, LWJGL 3.3.3 | released | engine ready, offered |
| 1.20.6 to 1.21.11 (as in `supportedVersions.json`) | 21 / 3.3.3 | Java 21, LWJGL 3.3.3 | released | engine ready, offered |
| 26.2 | 25 / 3.4.1 | Java 25, LWJGL 3.4.1 | test build from QuestCraft's `OpenXR-26.2` branch | offered for testing. On a Quest 3 a world opens and runs, at mostly 72 of 72 frames per second, and carries on after the headset's menu was open. The controller layout matches 1.21.11. Jumping with both grips (Climbey) isn't bound |
| 26.1.2 | 25 / 3.4.1 | Java 25, LWJGL 3.4.1 | test build, branch `mojolauncher-26.1` | offered for testing, **not tested on a headset yet**. Tested on a PC like the other 26.x versions |
| 26.1, 26.1.1 | 25 / 3.4.1 | Java 25, LWJGL 3.4.1 | none | engine ready, not offered because of 26.1.2 |
| 26.3 | 25 / 3.4.3 | Java 25, LWJGL 3.4.3, SDL | test build, branch `mojolauncher-26.3` | offered for testing, **not tested on a headset yet** |
| 26.4.1 | 25 / 3.4.3 | Java 25, LWJGL 3.4.3, SDL | test build, branch `mojolauncher-26.4`, from an alpha of Vivecraft | offered for testing, **not tested on a headset yet** |
| 26.4 | 25 / 3.4.3 | Java 25, LWJGL 3.4.3, SDL | the one for 26.4.1 | works on a PC, not offered because of 26.4.1 |

A version is only added to `supportedVersions.json` when it has a Vivecraft build and was tested on a headset. 26.1.2, 26.2, 26.3 and 26.4.1 are in the list of
this branch so that they can be tested. On a PC, the real games ran with these Vivecraft builds and the default mods, on MobileGlues, and on
a simulated OpenXR headset: opening a world, each button, pausing and resuming the VR session, and quitting. In 26.1.2, 26.3
and 26.4.1, terrain, water, animals, signs, particles and outlines looked right in both eyes, and the inventory did in 26.4.1. LWJGL's OpenXR module inside Vivecraft is 3.4.1, whose debug callback doesn't work with 3.4.3. Vivecraft only uses it when
its validation is turned on in the source.

All versions from 1.19.2 to 1.21.11 did the same on a PC with their released Vivecraft builds and default mods: they opened a world, terrain, water,
animals, signs, glass, a chest and both hands looked right in both eyes on MobileGlues, and quitting ended normally. With a simulated OpenXR headset, on desktop OpenGL,
all but 1.21.11 rendered a world in both eyes, but the game crashed in the PC's window library after saving, while it was closing. 1.21.11 couldn't create its eye textures on that PC, although it works on a Quest 3. The buttons
weren't tested in these versions, and **1.19.2 to 1.21.10 haven't been started on a headset with this engine**.

The separate test app can start a version over adb, without anyone in the headset. The headset has to be unlocked:
`adb shell am start -n com.qcxr.qcxr.mojotest/pojlib.UnityPlayerActivity --es launchVersion 26.4.1 --es openWorld <folder of a world>`.
`questtest/questtest.sh` in the branch `builds` does that for several versions, and collects the frame rate, logs and pictures.

The app reads both lists from `Constants.LISTS_URL`. Changes to them reach installed apps without an update.
LWJGL 3.4.1 no longer has the settings of its OpenVR module, so a Vivecraft for 26.x that still uses OpenVR
wouldn't start. The OpenXR one isn't affected. From 26.2, Minecraft can also render with Vulkan. QuestCraft stays on OpenGL.

| Mod loader | Status |
| --- | --- |
| Fabric, Quilt | supported |
| Forge, NeoForge | not supported. Their installers run programs that patch the game, which the launcher can't do yet. Creating an instance fails with a message instead of a crash later on. |

## What was tested

| | Compiled | Automated tests | Emulated ARM64 Android 10 | Headset |
| --- | --- | --- | --- | --- |
| Version, library and argument selection | yes | yes | JVM options used | no |
| Java 21 and 25 startup | yes | | yes | no |
| LWJGL, STB, FreeType, shaderc, SPIRV-Cross, OpenAL, JNA | yes | all native methods found | yes | no |
| OpenGL to an eye sized texture through MobileGlues | yes | | yes, with a software GPU | no |
| Keyboard and mouse from the launcher to GLFW | yes | | yes | no |
| OpenXR loader and VLoader for Vivecraft | yes | all native methods found | load, EGL handles are set | no |
| Unpacking the Java runtime | yes | yes | yes | no |
| Return to Unity after the game exits | yes | | the launcher is called, without Unity | no |
| Programs started by mods | yes | | no, the emulator can't start any | no |
| Minecraft with Vivecraft in VR | | | no | no |
