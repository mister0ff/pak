Monet Menu 0.2.0
Monet Menu + Utilidades

Install
1. Import Monet-Menu-0.2.0.levipack in LeviLauncher’s mod manager. Choose
   Replace if prompted to update Monet Menu.
2. Enable Monet Menu and fully restart Minecraft through LeviLauncher.
3. Open the floating leaf, then Customize → Appearance.

LeviLauncher 1.7.0
Monet supplies Material You colors to the Graphite palette. Graphite is
Levi’s default. If another palette is active, tap Use Material You on the
Appearance page to switch. Levi draws the panel, native toggles, cards and
palette previews. Monet tints the sidebar and floating leaves in place.

Use Levi’s System, Dark or Light setting. Enable AMOLED in dark mode for
a black menu surface whenever Dark or the dark system theme is active.
Wallpaper colors is available on Android 12 and later. Turning it off uses
Monet’s purple palette. Levi’s Accent source still lets you pick a custom
accent. To use the wallpaper accent as well, choose Palette color.

Your saved Monet wallpaper preference carries over. An explicitly saved
Monet mode seeds Levi’s color mode once if you haven't picked one in Levi.
Choosing a different native palette uses its own colors. Menu opacity,
floating button size and shape, and compact mode use Levi’s controls.

Utilidades
Appearance (and the Settings tab on older menus) now has an Utilidades card:
on-screen info (clock, battery, free RAM), custom brightness, keep screen on,
media volume, copy device info and clear app cache. Options you turn on are
reapplied when Monet Menu loads and undone when it is disabled.

Older menus
Official LeviLauncher 1.6.1 and Pocket Cosmos 1.6.0-1.1.2.1 and
1.6.1-1.1.2.1 use the previous skin. The Material You controls for those
versions are in the mod menu’s Settings tab.

Requirements and diagnostics
ARM64, Android 9 or later, launcher package org.levimc.launcher. Check
the MonetMenu log entries if the menu fails to pick up colors.
See VALIDATION.txt in the source archive for test coverage. In-game
appearance and input on a physical phone still need verification.

Build with GitHub Actions
Push this folder's contents to a repository (build.py at the root) and run the
"Build Monet Menu" workflow; download Monet-Menu-levipack from the run.

Build from source
Use Java 21 with jdk.compiler, Android SDK 35 android.jar, Android
build-tools D8 JAR, Android NDK r28c and Python 3 on Linux. Set ANDROID_JAR,
D8_JAR and ANDROID_NDK_HOME, then run
  python3 build.py

To check the package against a checkout of the launcher release, run
  python3 tests/check_artifact.py /path/to/LeviLauncher-Android
To compare the compiled host classes and resources in the 1.7.0 APK, run
  python3 tests/check_release.py /path/to/LeviLauncher-v1.7.0-release.apk /path/to/build-tools/35.0.0
To run the isolated Android UI tests with the v1.7.0 source checkout, use
  mvn -f tests/logo-runtime/pom.xml dependency:build-classpath -Dmdep.outputFile=classpath.txt
  python3 tests/logo-runtime/run.py tests/logo-runtime/classpath.txt /path/to/LeviLauncher-Android
The optional tests download Maven dependencies on first run.
