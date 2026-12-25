# Compatibility

"Engine ready" means that automated tests resolve the runtime, LWJGL, libraries and arguments from Mojang's real
metadata. **None of these have been played on a headset with this engine yet.**

| Minecraft | Asks for Java / LWJGL | Runs with | Vivecraft for QuestCraft | Status |
| --- | --- | --- | --- | --- |
| 1.19.2, 1.19.4, 1.20.1, 1.20.4 | 17 / 3.3.1 or 3.3.2 | Java 21, LWJGL 3.3.3 | released | engine ready, offered |
| 1.20.6 to 1.21.11 (as in `supportedVersions.json`) | 21 / 3.3.3 | Java 21, LWJGL 3.3.3 | released | engine ready, offered |
| 26.1, 26.1.2, 26.2 | 25 / 3.4.1 | Java 25, LWJGL 3.4.1 | only an unreleased 26.2 branch | engine ready, **not offered** |
| 26.3 | 25 / 3.4.3 | Java 25, LWJGL 3.4.1 | none | untested, not offered |

A version is only added to `supportedVersions.json` when it has a Vivecraft build and was tested on a headset.
From 26.2, Minecraft can also render with Vulkan. That needs a window, so QuestCraft has to stay on OpenGL.

| Mod loader | Status |
| --- | --- |
| Fabric, Quilt | supported |
| Forge, NeoForge | not supported. Their installers run programs that patch the game, which the launcher can't do yet. Creating an instance fails with a message instead of a crash later on. |

## What was tested

| | Compiled | Automated tests | Emulated ARM64 Android 10 | Headset |
| --- | --- | --- | --- | --- |
| Version, library and argument selection | yes | yes | command line used | no |
| Java 21 and 25 startup and exit | yes | | yes | no |
| LWJGL, STB, FreeType, shaderc, OpenAL, JNA | yes | all native methods found | yes | no |
| OpenGL to an eye sized texture through MobileGlues | yes | | yes, with a software GPU | no |
| Keyboard and mouse from the launcher to GLFW | yes | | yes | no |
| OpenXR loader and the EGL handles for Vivecraft | yes | all native methods found | loads, handles are set | no |
| Unpacking the Java runtime | yes | yes | yes | no |
| Return to Unity after the game exits | yes | | only the hook, on desktop Java | no |
| Minecraft with Vivecraft in VR | | | no | no |
