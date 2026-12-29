# Third-party components

## Included in this repository

| Component | Where | License |
|---|---|---|
| SDL 3.2.12 Android Java glue (`org.libsdl.app`), with small changes for a fixed-size render surface | `android/app/src/main/java/org/libsdl/app/` | zlib (© Sam Lantinga) |
| SDL dynapi function list (generated thunks) | `runtime/src/sdl_thunks.c` | zlib (© Sam Lantinga) |
| OpenGL API registry `gl.xml` (generated thunks) | `runtime/src/gl_thunks.c` | Apache-2.0 (© The Khronos Group Inc.) |
| pcrecomp runtime headers (`cpu64.h`, `eh64.c/.h`), adapted | `runtime/include/` | MIT (© sp00nz) |
| [libtess2](https://github.com/memononen/libtess2) fc52516, with one sum written in another order | `runtime/libtess2/` | SGI Free Software License B 2.0 (© Silicon Graphics, Inc.; refactored by Mikko Mononen), text in the folder |
| [Zstandard](https://github.com/facebook/zstd) 1.5.6, only the decompressor, in one file as its own script makes it | `third_party/zstd/` | BSD-3-Clause (© Meta Platforms, Inc. and affiliates), text in the folder |
| Gradle wrapper | `android/gradlew`, `android/gradle/wrapper/` | Apache-2.0 (© Gradle Inc.) |

## Fetched at build time (`tools/fetch_deps.sh`) and linked into the APK

| Component | Version | License |
|---|---|---|
| [pcrecomp](https://github.com/sp00nznet/pcrecomp) (lifter, build-time only) | 35548b8 + `tools/patches/pcrecomp-mewgenics.patch` | MIT |
| [SDL](https://github.com/libsdl-org/SDL) | 3.2.12 | zlib |
| [glslang](https://github.com/KhronosGroup/glslang) | 14.3.0 | BSD-3-Clause and others, see its `LICENSE.txt` |
| [SPIRV-Cross](https://github.com/KhronosGroup/SPIRV-Cross) | vulkan-sdk-1.4.304.0 | Apache-2.0 |
| [miniz](https://github.com/richgel999/miniz) | 3.0.2 | MIT |
| [libdeflate](https://github.com/ebiggers/libdeflate) (its zlib reader) | 1.25 | MIT |
| [stb_dxt](https://github.com/nothings/stb) | 6b5799b | MIT or public domain |
| [bcdec](https://github.com/iOrange/bcdec) | 80859ed | MIT or Unlicense |
| [iced-x86](https://github.com/icedland/iced) (`jit/`, Lazy JIT mode) | 1.22.0 | MIT |
| [Cranelift](https://github.com/bytecodealliance/wasmtime) (`cranelift-codegen`, `cranelift-frontend`, `jit/`, Lazy JIT mode) | 0.138.0 | Apache-2.0 WITH LLVM-exception |
| [tiny-skia](https://github.com/linebender/tiny-skia) (`panelkit/`) | 0.11 | BSD-3-Clause |
| [png](https://github.com/image-rs/image-png) (`panelkit/`) | 0.17 | MIT or Apache-2.0 |
| [miniz_oxide](https://github.com/Frommi/miniz_oxide) (`panelkit/`) | 0.8 | MIT, Zlib or Apache-2.0 |
| [serde_json](https://github.com/serde-rs/json) (`panelkit/`) | 1 | MIT or Apache-2.0 |

`jit/Cargo.lock` lists every crate that goes into the APK, with its exact version.

The full license texts ship with each fetched source tree in `third_party/`, and all of them are in the app: *Help*, *Licenses*
(`android/app/src/main/assets/licenses.txt`, made by `tools/licenses.py`; to be made again when a component changes).

## Shipped in the app

| Component | Version | License |
|---|---|---|
| [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) (start menu typeface, `android/app/src/main/assets/fonts/`) | Google Fonts, 2022 | SIL Open Font License 1.1 (text next to the file) |

## Not included

Mewgenics (© Glaiel Games / Edmund McMillen and Tyler Glaiel): neither its executable code, nor
code generated from it (`gen/`), nor its data (`resources.gpak`) are part of this repository.

## Steam client (achievements, cloud and the download of the game)

`android/native/steam/cm/`, `android_steam_jni.c`, `android_steam_tls.h` and `SteamTls.java` come from
[erofey88/isaac-repentance-plus-native-aarch64](https://github.com/erofey88/isaac-repentance-plus-native-aarch64) v1.2, under the
GNU GPL 3.0 (`android/native/steam/cm/LICENSE`), with changes that are listed at the top of each part. A program built with them is
under version 3 of the GPL. The mods by espi0207 that come next to it are not: see [`NOTICE.md`](NOTICE.md).

## Mods

The mod library shows what is published on [GameBanana](https://gamebanana.com), downloaded from there. Each mod belongs to its
author and has its own terms; none is part of this repository or of the app.
