package com.example.engine

data class DeviceProfileCompatibility(
    val profileKey: String,
    val title: String,
    val subtitle: String,
    val isSupported: Boolean,
    val buildCompat: String,    // Supported / Partial / Missing Config
    val installCompat: String,  // Ready / Needs Feature Declaration / Restricted
    val runtimeCompat: String,  // Ready / Adapt Needed / Unsupported
    val uiCompat: String,       // Responsive / Needs Layout Work / Unsupported
    val notes: List<String>,
    val gradleHint: String
)

object DeviceCompatibility {
    fun evaluate(
        manifestText: String,
        gradleText: String,
        minSdk: Int,
        hasCompose: Boolean,
        hasLeanback: Boolean,
        hasWear: Boolean,
        hasAutomotive: Boolean
    ): List<DeviceProfileCompatibility> {
        val hasTouchNotRequired = manifestText.contains("android.hardware.touchscreen") &&
            manifestText.contains("required=\"false\"")
        val hasTvBanner = manifestText.contains("android:banner")
        val hasTvLauncher = manifestText.contains("LEANBACK_LAUNCHER")
        val hasResizeable = !manifestText.contains("resizeableActivity=\"false\"")
        val hasLargeScreenHint = manifestText.contains("supports-screens") || hasCompose
        val hasWatchFeature = manifestText.contains("android.hardware.type.watch") || hasWear
        val hasAutoFeature = manifestText.contains("com.google.android.gms.car") ||
            manifestText.contains("android.hardware.type.automotive") || hasAutomotive
        val hasWindowSize = gradleText.contains("window") || hasCompose

        return listOf(
            DeviceProfileCompatibility(
                profileKey = "PHONE",
                title = "Android Phone",
                subtitle = "Portrait & landscape, multiple densities, API $minSdk+",
                isSupported = true,
                buildCompat = "Supported",
                installCompat = "Ready",
                runtimeCompat = "Ready",
                uiCompat = if (hasCompose) "Responsive" else "Needs Layout Work",
                notes = listOf(
                    "Standard handheld target supported by default.",
                    if (minSdk <= 24) "Broad compatibility including Realme 8 5G (Android 13)." else "Requires API $minSdk+ devices.",
                    if (hasCompose) "Jetpack Compose enables flexible density scaling." else "Verify dp/sp scaling across mdpi–xxxhdpi."
                ),
                gradleHint = "assembleDebug / assembleRelease"
            ),
            DeviceProfileCompatibility(
                profileKey = "TABLET",
                title = "Android Tablet",
                subtitle = "Large-screen, split-screen, multi-window, responsive nav",
                isSupported = true,
                buildCompat = "Supported",
                installCompat = "Ready",
                runtimeCompat = if (hasResizeable) "Ready" else "Adapt Needed",
                uiCompat = if (hasWindowSize) "Responsive" else "Needs Layout Work",
                notes = buildList {
                    add(if (hasResizeable) "Multi-window / split-screen resizing enabled." else "resizeableActivity=\"false\" blocks split-screen.")
                    add(if (hasLargeScreenHint) "Compose/large-screen support detected." else "Add sw600dp layouts or WindowSizeClass.")
                    add("Consider NavigationRail + List-Detail canonical layout for wide widths.")
                },
                gradleHint = "assembleDebug (universal APK)"
            ),
            DeviceProfileCompatibility(
                profileKey = "FOLDABLE",
                title = "Foldable",
                subtitle = "Folded/unfolded continuity, resizable posture transitions",
                isSupported = hasResizeable,
                buildCompat = "Supported",
                installCompat = "Ready",
                runtimeCompat = if (hasResizeable) "Adapt Needed" else "Unsupported",
                uiCompat = if (hasWindowSize) "Needs Layout Work" else "Needs Layout Work",
                notes = listOf(
                    if (hasResizeable) "App allows dynamic resizing across fold transitions." else "Enable resizeableActivity=true in manifest.",
                    "Test posture preservation with rememberSaveable / ViewModel state.",
                    "Add androidx.window library if hinge-aware layouts are needed."
                ),
                gradleHint = "assembleDebug (check configChanges)"
            ),
            DeviceProfileCompatibility(
                profileKey = "ANDROID_TV",
                title = "Android TV",
                subtitle = "Leanback launcher, D-pad focus, banner, remote nav",
                isSupported = hasTvLauncher || hasLeanback,
                buildCompat = if (hasLeanback || hasTvLauncher) "Supported" else "Missing Config",
                installCompat = if (hasTouchNotRequired) "Ready" else "Needs Feature Declaration",
                runtimeCompat = if (hasTvLauncher) "Ready" else "Adapt Needed",
                uiCompat = if (hasTvLauncher && hasTvBanner) "Needs Layout Work" else "Unsupported",
                notes = buildList {
                    if (!hasTvLauncher) add("Missing LEANBACK_LAUNCHER intent-filter category in AndroidManifest.xml.")
                    if (!hasTvBanner) add("Missing android:banner drawable for TV home screen.")
                    if (!hasTouchNotRequired) add("Declare <uses-feature android:name=\"android.hardware.touchscreen\" android:required=\"false\"/>.")
                    add("Ensure D-pad focus rings and 16:9 overscan safe padding.")
                },
                gradleHint = "Add tv-foundation / leanback before TV build"
            ),
            DeviceProfileCompatibility(
                profileKey = "CHROMEOS",
                title = "ChromeOS",
                subtitle = "Desktop windowing, keyboard/mouse hover, x86_64/arm64",
                isSupported = hasResizeable,
                buildCompat = "Supported",
                installCompat = if (hasTouchNotRequired) "Ready" else "Needs Feature Declaration",
                runtimeCompat = if (hasResizeable) "Ready" else "Adapt Needed",
                uiCompat = "Needs Layout Work",
                notes = listOf(
                    "Mark android.hardware.touchscreen required=\"false\" for non-touch Chromebooks.",
                    "Verify hover feedback and keyboard shortcuts for desktop ergonomics.",
                    "Avoid restricting ABI splits solely to armeabi-v7a."
                ),
                gradleHint = "Include x86_64 ABI or universal APK"
            ),
            DeviceProfileCompatibility(
                profileKey = "WEAR_OS",
                title = "Wear OS",
                subtitle = "Circular UI, compact watch face, standalone feature",
                isSupported = hasWatchFeature,
                buildCompat = if (hasWatchFeature) "Supported" else "Missing Config",
                installCompat = if (hasWatchFeature) "Ready" else "Restricted",
                runtimeCompat = if (hasWatchFeature) "Ready" else "Unsupported",
                uiCompat = if (hasWatchFeature) "Needs Layout Work" else "Unsupported",
                notes = listOf(
                    if (hasWatchFeature) "Wear OS feature declaration detected." else "Project does not target Wear OS (separate module recommended).",
                    "Requires androidx.wear.compose dependencies and round-screen safe insets."
                ),
                gradleHint = "Separate :wear module recommended"
            ),
            DeviceProfileCompatibility(
                profileKey = "AUTOMOTIVE",
                title = "Android Automotive OS",
                subtitle = "Driver-safe UI, Car App Library, restricted motion",
                isSupported = hasAutoFeature,
                buildCompat = if (hasAutoFeature) "Supported" else "Missing Config",
                installCompat = if (hasAutoFeature) "Ready" else "Restricted",
                runtimeCompat = if (hasAutoFeature) "Ready" else "Unsupported",
                uiCompat = if (hasAutoFeature) "Needs Layout Work" else "Unsupported",
                notes = listOf(
                    if (hasAutoFeature) "Automotive descriptor detected." else "No Automotive Car App descriptor found in manifest.",
                    "Requires Google Play Car App Library compliance and parked/driving UX split."
                ),
                gradleHint = "Separate :automotive module recommended"
            )
        )
    }
}
