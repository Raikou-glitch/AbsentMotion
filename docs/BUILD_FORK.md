# Building a fork of AbsentMotion (5.5.3)

These instructions supplement [BUILD.md](BUILD.md), [windows/README.md](../windows/README.md) and [macos/README.md](../macos/README.md). The desktop and Android builds share the Kotlin UI and C++ engine but have distinct Gradle projects.

## Source checkout

```sh
git clone --branch fix/build-and-export-audit https://github.com/Raikou-glitch/AbsentMotion.git
cd AbsentMotion
git submodule update --init --recursive
```

For an existing checkout, run `git submodule sync --recursive` before `git submodule update --init --recursive`. FFamp must resolve to the original FFamp repository, not a repository under the name of the fork owner. Do not change the pinned submodule revisions.

Use JDK 21 (JetBrains Runtime 21 is preferred for desktop builds), Git, Python 3, CMake and Ninja. Allow at least 15 GB for the Android SDK, Skia and Gradle; multiple desktop builds and their dependencies need additional space.

## Android

Use Linux or macOS; the checked-in Skia Android script does not support a native Windows host. Install SDK platform `android-37.0`, build-tools `37.0.0`, NDK `30.0.16248370` and SDK CMake `3.31.6`. Set `JAVA_HOME`, `ANDROID_HOME` and, if necessary, `ANDROID_NDK`; create `local.properties` with `sdk.dir=/absolute/path/to/sdk`.

```sh
tools/build_skia.sh
./gradlew -PamTest=true :app:assembleFossDebug
```

The debug APK is under `android/build/outputs/apk/foss/debug/`. `-PamTest=true` gives the app a separate ID and project data. For Android 8–12, run `tools/build_skia.sh compat` and `./gradlew :app:assembleCompatDebug`; for 32-bit ARM, use `tools/build_skia.sh compat32` and `./gradlew :app:assembleCompat32Release`. See BUILD.md for x86_64 Chromebook builds.

### GitHub Actions

In the fork, enable its Actions workflows if needed. Open the **build** workflow, choose **Run workflow**, select the fix branch, set `subdir` to `.` and leave `diagnostic` false. The jobs build and upload unsigned APK artifacts (`foss-apk`, `compat-apk`, `x86_64-apk`) and test reports. Release APKs must be signed with your own key before installation; never commit signing keys or passwords. The workflow currently does not package Windows, macOS or iOS apps.

## Windows (x64)

Use a Windows x64 machine, with Visual Studio Build Tools (Desktop development with C++), LLVM/clang-cl, CMake, Ninja, Git Bash, NASM, Python, an Android SDK containing `android.jar` (or `AM_ANDROID_API` from BUILD.md), and JDK/JBR 21. Prepare the checkout of Skia at commit `95ee33d7ec7791ab9c071675710a14fe6408ae4f`; fetch dependencies and apply the repository's Skia patches as described in BUILD.md. Follow [windows/README.md](../windows/README.md) for the GN arguments and required Skia library and ICU-data paths. The source does not include prebuilt Skia or an end-to-end Windows Skia setup script.

From Git Bash launched inside the Visual Studio x64 developer shell, build FFamp's dependencies:

```sh
third_party/FFamp/third_party/build_windows.sh /c/am-deps/ffamp
```

Then use PowerShell in the repository once Skia is ready. Set actual paths:

```powershell
$env:JAVA_HOME = 'C:\path\to\jbr-21'
$env:ANDROID_HOME = 'C:\path\to\Android\Sdk'
$env:SKIA_DIR = 'C:\path\to\AbsentMotion\third_party\skia'
$env:FFAMP_DEPS = 'C:\am-deps\ffamp'
.\gradlew.bat -p pc run
.\gradlew.bat -p pc packageAmpack
```

The app image is in `pc/build/compose/binaries/main/app/AbsentMotion`; the EXE installer and `.ampack` are under `pc/build/compose/binaries/main/ampack/`. The fork does not possess the upstream project's release-signing credentials.

## macOS (Apple silicon and Intel)

Use macOS, Xcode command-line tools, JDK/JBR 21 for the CPU you intend to build, CMake, Ninja, Meson, NASM, Python and an Android SDK or `AM_ANDROID_API`. Build the pinned Skia with Metal/Ganesh, bundled ICU, HarfBuzz and FreeType. The engine expects static libraries in `third_party/skia/out/mac-ft-arm64` or `third_party/skia/out/mac-ft-x64`. The public checkout does not provide complete macOS GN build arguments; see the native library list in `macos/native/macos.cmake` and the platform README. The following commands assume that Skia has already been prepared.

```sh
third_party/FFamp/third_party/build_mac.sh arm64 "$HOME/am-deps/mac-arm64"
FFAMP_DEPS="$HOME/am-deps/mac-arm64" JAVA_HOME=/path/to/arm64-jbr-21 ./gradlew -p pc -Ptarget=macos-arm64 packageDmg
```

For Intel:

```sh
third_party/FFamp/third_party/build_mac.sh x86_64 "$HOME/am-deps/mac-x64"
FFAMP_DEPS="$HOME/am-deps/mac-x64" JAVA_HOME=/path/to/x64-jbr-21 arch -x86_64 /bin/sh ./gradlew -p pc -Ptarget=macos-x64 packageDmg
```

On an Intel Mac, the normal `./gradlew -p pc run` now selects Intel native libraries. Packaging produces a DMG under `pc/build/compose/binaries/main/dmg/`. These are development builds; distribution requires your own signing and notarization setup.

## iOS / iPadOS

The README mentions prebuilt IPA releases for iOS 17 and later, but the inspected 5.5.3 public checkout has no iOS source directory, Xcode project, Swift files or Kotlin/Native iOS target. There is no source build command to produce a working IPA from this checkout. Obtain the actual iOS build source and instructions from the maintainer; an Android APK or macOS app cannot simply be converted to an IPA.

## Tests

```sh
python3 tools/bug_regression_check.py
python3 tools/effect_lint.py
python3 tools/ui_contract_check.py
./gradlew :app:testFossDebugUnitTest --tests app.absentmotion.export.ExportNameTest
sh tools/check.sh --quick
```

The final two commands require the complete Gradle/SDK environment. Real rendering, media export, platform packaging and GPU testing require their respective native dependencies and target operating systems.
