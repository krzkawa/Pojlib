# The MojoLauncher engine

Pojlib runs Minecraft with the engine of [MojoLauncher](https://github.com/MojoLauncher/MojoLauncher), a
maintained launcher that grew out of PojavLauncher. This page is about how the two fit together, and how to update it.

## What comes from where

| Part | Source | Where |
| --- | --- | --- |
| GLFW for Android (`libglfw`), graphics loading (`libmojoexec`), JVM startup (`libmojort`) | MojoLauncher, with a small patch | `src/main/jni/mojolauncher` |
| The Java side of those libraries | MojoLauncher | `src/main/java/git/artdeell/{dnbootstrap,mojoexec}` |
| The rest of MojoLauncher's Java API that native code calls | QuestCraft | `src/main/java/git/artdeell/mojo` |
| LWJGL 3.3.3, 3.4.1 and 3.4.3 | [unilwjgl3-builder](https://github.com/MojoLauncher/unilwjgl3-builder), as listed in `substitutions.json` | downloaded on the headset |
| `substitutions.json`, FreeType, shaderc, SPIRV-Cross, OpenAL | MojoLauncher's binaries | downloaded by the build, see `engine.lock` |
| MobileGlues 2.0.1, the renderer | its repository, with a patch | downloaded by the build, see `engine.lock` |
| SDL 3.5.3, the window library since Minecraft 26.3 | [MojoLauncher's fork](https://github.com/MojoLauncher/MojoSDL), with a patch | downloaded by the build, see `engine.lock` |
| Voice chat codecs: Opus, RNNoise, LAME, Speex | the repositories of Simple Voice Chat's author, compiled for Android | downloaded by the build, see `engine.lock` |
| `libflite`, the narrator's speech library | QuestCraft | `src/main/jni/questcraft` |
| Java 21 and 25 | [jre-download](https://github.com/MojoLauncher/jre-download) | downloaded on the headset, see `JavaRuntime` |
| OpenXR handles (`libvloader`, `libqcxr`) | QuestCraft | `src/main/jni/questcraft` |
| Version selection, installation, launch arguments | QuestCraft | `src/main/java/pojlib/engine` |

Unity only uses `pojlib.API`, `pojlib.UnityPlayerActivity` and the instance fields. Those kept their names and
signatures, so the engine can change without the Unity project noticing.

## How a launch works

1. `API.prelaunch` calls `GameInstaller`, which installs what is missing and stores the Java version and JVM
   arguments in the instance. `Substitutions` replaces Mojang's LWJGL with MojoLauncher's here. Instances of
   older versions of QuestCraft are migrated, which needs an internet connection once.
2. `JREUtils` sets the environment and installs the Java runtime when needed.
3. `JvmLauncher.setupGraphics` loads MobileGlues through MojoExec, and tells GLFW the size of the window.
4. `LaunchCommand` builds the JVM options, and MojoLauncher's `JavaRunner` starts the JVM in Unity's process.
5. Minecraft creates its window. There is no Android surface in VR, so GLFW or SDL gives it a pbuffer.
6. Vivecraft gets that context through `VLoader`, and gives OpenXR the frames for both eyes.
7. When the game exits or crashes, native code calls `ExitActivity`, which goes back to Unity.

## Decisions

- **MojoLauncher's sources are copied, not a dependency.** It is an app and doesn't publish its engine as a
  library. The copy has as few changes as possible, all marked with `QuestCraft:`.
- **Two changes to GLFW.** The EGL config has to support pbuffers and OpenGL ES 3, because the context is shared with
  OpenXR. The input queue drops events that don't fit: a game that is loading doesn't poll, and controllers
  would fill the memory behind the queue.
- **ZGC without NUMA support.** ZGC turns it on by default and calls `get_mempolicy`, which isn't in Android's list of
  allowed system calls, so Android kills the app.
- **`mojort` only resets the signals that the JVM handles.** MojoLauncher resets all of them before it starts the JVM.
  Unity keeps running in the same process here, and its garbage collector stops threads with SIGPWR and SIGXCPU.
  Without its handlers, the next collection kills the app. Android's handler for SIGSYS also stays, so a crash
  report says which system call was blocked.
- **MobileGlues instead of MojoLauncher's own renderer.** That one is only available as a build artifact behind a
  GitHub login. MobileGlues is what QuestCraft used before.
- **LWJGL is at least 3.3.3.** Vivecraft brings the OpenXR and OpenVR modules of 3.3.3, so the core has to match.
- **The game waits for the lobby.** An app can only have one OpenXR instance. Vivecraft calls `VLoader.setupAndroid` before it
  creates its own, which sets `API.gameReady` and returns when the lobby has set `API.lobbyClosed`, or after 10 seconds.
  Released versions of Vivecraft also wait for a fixed time, but the one for 26.2 doesn't and failed with `XR_ERROR_LIMIT_REACHED`.
- **The hidden lobby slows down.** Unity keeps running behind the game. Once the lobby has closed its VR session, it stops drawing
  and only updates 5 times a second, so the game gets the processor.
- **A stopped VR session is a pause.** The headset stops the session when it's taken off or its menu pauses the app. The Vivecraft
  for 26.2 and newer pauses the world until the session is ready again, and only closes the game when the session is exiting or lost.
- **The menu room is around the player.** Vivecraft puts it at the origin of the stage. With a stationary boundary the Quest
  reports a point that can be meters away and turned around, and recentering doesn't change it. Our Vivecraft for 26.x moves its
  space to the player when the menu room opens, and when the player recenters the view.
- **Older versions get both changes from a small mod.** The source of QuestCraft's Vivecraft for 1.21.11 and older isn't
  public in the state of the released files. `engine/vivecraft-session` is a Fabric mod that changes those files while they
  load. One build works from 1.19.2 to 1.21.11. Build it with `gradle build` (Gradle 9.3, Java 21).
- **SDL without a window.** Minecraft 26.3 replaced GLFW with SDL, whose Android driver needs a surface and an activity
  of its own. `engine/sdl/headless.patch` lets SDL's `offscreen` driver use the EGL display that MojoExec set up, and
  start without its Java part. `JvmLauncher` selects that driver with `SDL_VIDEO_DRIVER`, and `LaunchCommand` tells LWJGL where
  the library is. `engine/sdl/build.sh` builds it.
- **Minecraft renders with OpenGL.** From 26.4 it prefers Vulkan, but Vivecraft and MobileGlues were only tested with
  OpenGL. The launcher passes `--graphicsBackend opengl`, which older versions ignore.
- **The world is saved when the app is closed.** Android gives an app a few seconds after its activity is destroyed.
  `UnityPlayerActivity` first asks the game to exit and waits up to 8 seconds for it. This hasn't been tested on a headset yet.
- **MobileGlues gets multiview.** The Vivecraft for 26.2 and newer draws both eyes in one pass with `GL_OVR_multiview2`, which saves
  processor time. MobileGlues had an empty function for it. `engine/mobileglues/multiview.patch` passes it on to the driver
  and keeps `num_views` in translated shaders, `engine/mobileglues/build.sh` builds the library.
- **Java thread priorities are on.** The game gives its server, world generation and chunk threads a low priority, which
  Java ignores on Linux by default. They took the cores from the render thread while a world loaded.
- **LWJGL 3.3.3 gets one more method.** Vivecraft was compiled against QuestCraft's old fork of LWJGL, whose `MemoryUtil`
  has a `memCopy(long, long, int)`. All OpenXR structs of Vivecraft use it and MojoLauncher's build doesn't have it, so VR
  didn't start. The Gradle task `addVivecraftMethod` adds it to the jar that is pinned in `engine.lock`, and
  `VivecraftLwjgl` puts the result on the class path instead of the original. A Vivecraft that is compiled against the
  official LWJGL wouldn't need this.
- **Java 17 isn't used.** Minecraft 1.19 and 1.20 run on Java 21, as they did in QuestCraft before. It has the
  generational ZGC, whose short pauses matter for VR. Java 25 also uses compact object headers to save memory.
- **JNA natives are downloaded per version.** JNA refuses natives of another version, and QuestCraft shipped only one.
- **Voice chat gets its codecs from us.** Simple Voice Chat unpacks codecs that are made for desktop Linux, which Android can't
  load. The mod then uses a slower Opus in Java and has no noise suppression, gain control or recording. `engine/voicechat/build.sh`
  compiles the same releases for Android, and `mojort` loads those instead. `NativeReplacements` lists the checksums
  of the libraries they replace. The mod has them in the name of the folder it unpacks to, so a version of the mod with other codecs
  is left alone and keeps using Java. Those are the versions for 1.19.4, 1.20.4 and 1.20.6.
- **The microphone is OpenAL's.** Voice chat records through the OpenAL in the engine, which uses Android's AAudio. The app needs
  the microphone permission, which the Unity project asks for.
- **The narrator uses Android's text to speech.** Minecraft calls the speech library Flite on Linux. Our `libflite` has the functions
  it uses, and passes the text to `pojlib.engine.Narrator`. Android's text to speech starts when the narrator says something
  for the first time. `libflite` attaches the narrator's thread to Android's runtime only while it speaks, because
  Android ends the app when an attached thread stops.
- **commons-compress stays at 1.24.0.** The D8 of Android Gradle Plugin 7.4.2, which Unity 2022.3 uses, crashes on
  1.25.0, and on the commons-lang3 that 1.26 needs.
- **Left out of MojoLauncher:** Turnip and the other renderers, the Forge installer, and its user interface.

## Updating

1. Copy the new sources over `src/main/jni/mojolauncher`: `glfw` and `mojoexec` are submodules of MojoLauncher, and
   `mojort` is `app_mojo/src/main/jni`. Only the files that are there now are needed. Then apply the changes again:
   `patch -p1 -d src/main/jni/mojolauncher < src/main/jni/questcraft/mojolauncher.patch`
2. Copy the classes in `src/main/java/git/artdeell/{dnbootstrap,mojoexec}`, and compare our `git/artdeell/mojo`
   with what the native code looks up.
3. Set `mojoCommit` in `gradle.properties` and write the new addresses and hashes to `engine.lock`. The revision and
   hashes of the Java runtimes are in `JavaRuntime`.
4. Build, run the tests and check that no native method lost its implementation:
   ```
   ./gradlew testDebugUnitTest assembleRelease
   tools/check_jni.py build/outputs/aar/Pojlib-release.aar [vivecraft.jar ...]
   tools/check_linkage.py [--lwjgl 3.4.3] build/outputs/aar/Pojlib-release.aar vivecraft.jar ...
   ```
5. Add the metadata of new Minecraft versions to `src/test/resources/versions`. `SupportedVersionsTest` fails for
   a version in `supportedVersions.json` that the engine has no parts for.

The build needs JDK 17 and NDK 27.3.13750724, and `git lfs pull` for the libraries in `src/main/jniLibs` and
`src/main/jni`.
