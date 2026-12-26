# Test builds of Pojlib

Unofficial builds of the branch [mojolauncher-migration](https://github.com/krzkawa/Pojlib/tree/mojolauncher-migration), made with
`./gradlew assembleRelease`. They go into `Assets/Plugins/Android/Pojlib-release.aar` of
[QCXR-XR-Wrapper](https://github.com/krzkawa/QCXR-XR-Wrapper/tree/mojolauncher-migration).

| File | Commit | SHA-256 |
| --- | --- | --- |
| `Pojlib-release-5.aar` | 19192fe | c2ecb79a89b6b7f630dac893cb327e47d43b41946ef875177e508542f136956a |
| `Pojlib-release-6.aar` | c1c82b2 | 1e4bdd27fc3ad6f5a72bb2bc0f7a1e4d0bd11b14ca576652375743fe3d2b0d7c |
| `Pojlib-release-7.aar` | 19f989f | b46a68cb78ab890ead3ea9f342f22374f284db83b91611f41226b1cf7e29fce3 |
| `Pojlib-release-8.aar` | 30962ee | d4f02feb871c8e5164e6e93e0b431848209dd04e241ebcc4b722fc0d9af1c9cd |

`mobileglues/libmobileglues.so`: [MobileGlues](https://github.com/MobileGL-Dev/MobileGlues) 2.0.1 (LGPL-2.1) with GL_OVR_multiview2 added. The change and the build script are in
`engine/mobileglues/` of the branch `mojolauncher-migration`.

`sdl/libSDL3.so`: [MojoLauncher's SDL](https://github.com/MojoLauncher/MojoSDL) 3.5.3 (zlib license), changed to run without an Android window. The change and the
build script are in `engine/sdl/` of the same branch.
