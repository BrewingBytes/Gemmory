import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // Firebase (#12): google-services.json (committed; it names the project, it isn't a secret) and Crashlytics,
    // which also uploads the release R8 mapping file so Console stack traces are readable.
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

// Release signing reads the upload key from local.properties (git-ignored); the keystore lives outside the repo.
// Keys: gemmory.upload.storeFile, gemmory.upload.storePassword, gemmory.upload.keyAlias, gemmory.upload.keyPassword.
// Without them the release build is unsigned and Play rejects it.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val uploadStoreFile: String? = localProps.getProperty("gemmory.upload.storeFile")

/** Remote pictures (#43): `pictures/v1/` in this (public) repo, served by GitHub. README → Publishing remote pictures. */
val REMOTE_PICTURES_URL = "https://raw.githubusercontent.com/BrewingBytes/Gemmory/main/pictures/v1/"

kotlin {
    jvmToolchain(17)
    // #163: a new warning fails the build, so the list stays empty (workflow.md).
    compilerOptions { allWarningsAsErrors.set(true) }
}

android {
    namespace = "com.brewingbytes.gemmory"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.brewingbytes.gemmory"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 35
        versionName = "1.1.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Frame-timing runs (@PerfTest) only on request: am instrument -e annotation com.brewingbytes.gemmory.PerfTest
        // (the runner takes one annotation here; @DeviceCheck tests skip themselves unless -e deviceChecks true).
        testInstrumentationRunnerArguments["notAnnotation"] = "com.brewingbytes.gemmory.PerfTest"

        // Google's sample AdMob IDs: debug builds and connected tests only ever get test ads. Release builds take the
        // production IDs from gradle.properties (T34), checked by :shared:validateReleaseAdIds.
        manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("String", "ADMOB_REWARDED", "\"ca-app-pub-3940256099942544/5224354917\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL", "\"ca-app-pub-3940256099942544/1033173712\"")
        // The 1.0.7 ad spots' own units (ad-spots CEO D2): Google's rewarded and rewarded interstitial test units.
        buildConfigField("String", "ADMOB_BONUS", "\"ca-app-pub-3940256099942544/5224354917\"")
        buildConfigField("String", "ADMOB_GIFT", "\"ca-app-pub-3940256099942544/5224354917\"")
        buildConfigField("String", "ADMOB_AGAIN", "\"ca-app-pub-3940256099942544/5224354917\"")
        buildConfigField("String", "ADMOB_REWARDED_INTERSTITIAL", "\"ca-app-pub-3940256099942544/5354046379\"")
        // The 1.1.2 placements (ad-placements.md): Google's interstitial and adaptive banner test units.
        buildConfigField("String", "ADMOB_HALFWAY", "\"ca-app-pub-3940256099942544/1033173712\"")
        buildConfigField("String", "ADMOB_CANVAS_OPEN", "\"ca-app-pub-3940256099942544/1033173712\"")
        buildConfigField("String", "ADMOB_GALLERY_BANNER", "\"ca-app-pub-3940256099942544/9214589741\"")
        // UMP debug settings for device checks: `-Pgemmory.umpDebugEea=true` forces the EEA geography,
        // `-Pgemmory.umpDebugUsState=true` a regulated US state (T34: the US-states form, GPP strings for UsPrivacyTest),
        // `-Pgemmory.umpTestDevice=<hashed id from logcat>` marks the device as a test device. Debug builds only.
        buildConfigField("boolean", "UMP_DEBUG_EEA", "false")
        buildConfigField("boolean", "UMP_DEBUG_US_STATE", "false")
        buildConfigField("String", "UMP_TEST_DEVICE", "\"\"")
        buildConfigField("boolean", "FAKE_BILLING", "false")
        // Ads (#203): off in release until AdMob links the app (gradle.properties `gemmory.ads.enabled`). Off means no ad
        // SDK start and no video offers; what a video gives is free. Debug builds and connected tests keep ads on (test
        // IDs) unless `-Pgemmory.adsOff=true`, which shows the release's ads-off app.
        buildConfigField("boolean", "ADS_ENABLED", "true")
        // Crashlytics and Analytics send from release builds only (#12). The manifest reads the same switch.
        buildConfigField("boolean", "FIREBASE", "true")
        manifestPlaceholders["firebaseEnabled"] = "true"
        // Remote pictures (#43): the catalog folder (pictures/v1/ on main), checked once a day. Debug builds can point it
        // elsewhere with `-Pgemmory.remotePicturesUrl=…` (a local test server, say).
        buildConfigField("String", "REMOTE_PICTURES_URL", "\"$REMOTE_PICTURES_URL\"")
        // Play Games achievements (#49): on in release builds once games-ids.xml has the project id.
        buildConfigField("boolean", "PLAY_GAMES", "true")
        // The streak celebration (#101, O5): one switch turns it (and #102's nudge) off. Debug builds can try either
        // with `-Pgemmory.streakCelebration=false`.
        buildConfigField("boolean", "STREAK_CELEBRATION", "true")
        // The install referrer (T46): Play's, unless a debug build sets `-Pgemmory.fakeReferrer=<utm string>`
        // (`utm_source=share&utm_medium=bundled&utm_content=<id>`, say), which a fresh install reads instead.
        buildConfigField("String", "FAKE_REFERRER", "\"\"")
        // The shared renderers (iOS Stage 1a, T62, eng R10-8): on from the 1a release. A hotfix build sets
        // `-Pgemmory.sharedRenderer=false` to draw with the old ones. Set here only, never per build type, so debug and
        // release always agree; SharedRendererSwitchTest pins the value that ships.
        buildConfigField("boolean", "SHARED_RENDERER", providers.gradleProperty("gemmory.sharedRenderer").getOrElse("true"))
    }

    signingConfigs {
        if (uploadStoreFile != null) {
            create("upload") {
                storeFile = file(uploadStoreFile)
                storePassword = localProps.getProperty("gemmory.upload.storePassword")
                keyAlias = localProps.getProperty("gemmory.upload.keyAlias")
                keyPassword = localProps.getProperty("gemmory.upload.keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "UMP_DEBUG_EEA", providers.gradleProperty("gemmory.umpDebugEea").getOrElse("false"))
            buildConfigField("boolean", "UMP_DEBUG_US_STATE", providers.gradleProperty("gemmory.umpDebugUsState").getOrElse("false"))
            buildConfigField("String", "UMP_TEST_DEVICE", "\"${providers.gradleProperty("gemmory.umpTestDevice").getOrElse("")}\"")
            // Debug builds use the fake billing backend (src/debug) unless `-Pgemmory.fakeBilling=false`, which the
            // license-tester run on a Play Store emulator needs (#8). Release builds always use Google Play.
            buildConfigField("boolean", "FAKE_BILLING", providers.gradleProperty("gemmory.fakeBilling").getOrElse("true"))
            buildConfigField("boolean", "ADS_ENABLED", (providers.gradleProperty("gemmory.adsOff").getOrElse("false") != "true").toString())
            // Debug builds keep crashes, non-fatals and events on the phone (Logcat) unless `-Pgemmory.firebaseInDebug=true`.
            val firebaseInDebug = providers.gradleProperty("gemmory.firebaseInDebug").getOrElse("false")
            buildConfigField("boolean", "FIREBASE", firebaseInDebug)
            manifestPlaceholders["firebaseEnabled"] = firebaseInDebug
            val remoteUrl = providers.gradleProperty("gemmory.remotePicturesUrl").getOrElse(REMOTE_PICTURES_URL)
            buildConfigField("String", "REMOTE_PICTURES_URL", "\"$remoteUrl\"")
            // Debug builds log achievements to Logcat and hide the Settings row unless `-Pgemmory.playGames=true`, which
            // also needs the debug key's SHA-1 on a Play Games OAuth client (README → Play Games setup). The debug manifest
            // removes the SDK's init provider, which would start Play Games regardless (#113).
            buildConfigField("boolean", "PLAY_GAMES", providers.gradleProperty("gemmory.playGames").getOrElse("false"))
            buildConfigField("boolean", "STREAK_CELEBRATION", providers.gradleProperty("gemmory.streakCelebration").getOrElse("true"))
            val fakeReferrer = providers.gradleProperty("gemmory.fakeReferrer").getOrElse("").replace("\\", "").replace("\"", "")
            buildConfigField("String", "FAKE_REFERRER", "\"$fakeReferrer\"")
        }
        release {
            // R8: the mapping file goes into the App Bundle, so Play Console shows readable stack traces for crashes
            // and ANRs. No native debug symbols to add: the only .so files (ML Kit face detection, androidx graphics)
            // ship already stripped, so Play's "no native debug symbols" note stays.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (uploadStoreFile != null) signingConfig = signingConfigs.getByName("upload")
            // Real ads (T34): the committed production IDs. The task below fails the build when any is missing or a test ID.
            manifestPlaceholders["admobAppId"] = providers.gradleProperty("gemmory.admob.appId").getOrElse("")
            buildConfigField("String", "ADMOB_REWARDED", "\"${providers.gradleProperty("gemmory.admob.rewardedUnit").getOrElse("")}\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL", "\"${providers.gradleProperty("gemmory.admob.interstitialUnit").getOrElse("")}\"")
            for ((field, property) in listOf(
                "ADMOB_BONUS" to "bonusUnit",
                "ADMOB_GIFT" to "giftUnit",
                "ADMOB_AGAIN" to "againUnit",
                "ADMOB_REWARDED_INTERSTITIAL" to "rewardedInterstitialUnit",
                "ADMOB_HALFWAY" to "halfwayUnit",
                "ADMOB_CANVAS_OPEN" to "canvasOpenUnit",
                "ADMOB_GALLERY_BANNER" to "galleryBannerUnit",
            )) {
                buildConfigField("String", field, "\"${providers.gradleProperty("gemmory.admob.$property").getOrElse("")}\"")
            }
            buildConfigField("boolean", "ADS_ENABLED", providers.gradleProperty("gemmory.ads.enabled").getOrElse("false"))
        }
        // Release-like build for the frame-timing check (#117): R8 and not debuggable, like what players run, but signed
        // with the debug key so Test Lab installs it beside its test APK. Nothing leaves the phone: Google's test ad IDs,
        // no Firebase, no Play Games, the fake billing backend. `-Pgemmory.firebaseInPerf=true` sends its events to
        // Firebase for the DebugView check of the launch funnel (T46), still with the test ad IDs.
        create("perf") {
            initWith(getByName("release"))
            proguardFile("proguard-perf.pro")
            testProguardFile("proguard-perf-test.pro")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_REWARDED", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL", "\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String", "ADMOB_BONUS", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_GIFT", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_AGAIN", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_REWARDED_INTERSTITIAL", "\"ca-app-pub-3940256099942544/5354046379\"")
            // The 1.1.2 placements (ad-placements.md): Google's interstitial and adaptive banner test units.
            buildConfigField("String", "ADMOB_HALFWAY", "\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String", "ADMOB_CANVAS_OPEN", "\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String", "ADMOB_GALLERY_BANNER", "\"ca-app-pub-3940256099942544/9214589741\"")
            val firebaseInPerf = providers.gradleProperty("gemmory.firebaseInPerf").getOrElse("false")
            buildConfigField("boolean", "FIREBASE", firebaseInPerf)
            manifestPlaceholders["firebaseEnabled"] = firebaseInPerf
            buildConfigField("boolean", "PLAY_GAMES", "false")
            buildConfigField("boolean", "FAKE_BILLING", "true")
            configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> { mappingFileUploadEnabled = false }
        }
    }

    sourceSets {
        getByName("main") {
            // The copy of all twelve languages lives in composeApp's Compose resources since T63 (one source for
            // Android and iOS). The folder is laid out as res (values-xx/strings.xml), so aapt reads it as it is and
            // R.string / R.plurals stay unchanged.
            res.directories.add("../composeApp/src/commonMain/composeResources/files/strings")
        }
        getByName("perf") {
            kotlin.directories.add("src/debug/kotlin")
        }
        getByName("androidTest") {
            // The shared renderers' golden checks (T62): composeApp's golden bar code, and goldens/ on the classpath.
            kotlin.directories.add("../composeApp/src/goldenTest/kotlin")
            resources.directories.add("../goldens")
        }
    }

    // Connected tests run against debug; `-Pgemmory.testBuildType=perf` runs them against the release-like build (#117).
    testBuildType = providers.gradleProperty("gemmory.testBuildType").getOrElse("debug")

    // The app's languages (T49, #136): English plus the eleven. The filter also keeps out the other languages that
    // AndroidX and Play services bring, and the generated locale config lists these under Settings → Apps → Language on
    // Android 13+ (X1). Every install carries every language (E2): no language splits, so a per-app pick needs no download.
    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en", "de", "es", "pt-rBR", "fr", "it", "ro", "pl", "tr", "hu", "bg", "ja")
        // The strings files reach the APK twice: as res (sourceSets above) for Android code, and as composeResources
        // assets, read by shared code through Words (T64; the same reader iOS uses).
    }
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // #163: no lint warning ships, and there is no baseline.
        warningsAsErrors = true
        abortOnError = true
        // One scoped ignore, with the test that covers it (T64): see the file.
        lintConfig = file("lint.xml")
    }
}

dependencies {
    implementation(project(":shared"))
    // The shared renderers (iOS Stage 1a, T62); Stage 1c moves the screens there too.
    implementation(project(":composeApp"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.process)
    // Rewarded + interstitial ads and the UMP consent form (#7). Real units in release builds (T34, BuildConfig.ADMOB_*).
    implementation(libs.play.services.ads)
    constraints {
        // #200: AdMob's hsdp 2.0.1 crashes on a missing intent extra; 2.2.0 (same API AdMob calls) finishes instead.
        implementation(libs.play.hsdp) { because("hsdp 2.0.1 HsdpShimActivity throws targetPackageName is null (#200)") }
    }
    implementation(libs.ump)
    // Unity Ads as a second bidder through AdMob mediation (T34, ad-mediation.md). No code races the two SDKs.
    implementation(libs.unity.ads)
    implementation(libs.unity.adapter)
    // Reads the US-states opt-out UMP stores (IABGPP_HDR_GppString) for Unity's privacy.consent (T34).
    implementation(libs.iabgpp.encoder)
    // Play Billing (#8): VIP subscriptions and remove_ads. Its manifest adds com.android.vending.BILLING.
    implementation(libs.play.billing.ktx)
    // Play Games Services v2 (#49): achievements only, automatic sign-in. No leaderboards or friends.
    implementation(libs.play.services.games.v2)
    // Play In-App Review (T39): Play's own rating sheet after a finished picture (always on since T52).
    implementation(libs.play.review)
    // Play's in-app update (1.0.10): the forced update below the catalog's minimum, and the gentle sheet.
    implementation(libs.play.app.update)
    // Play Install Referrer (T46): read once at a fresh install's first launch, on the phone, for T50's shared picture.
    implementation(libs.installreferrer)
    // The home-screen streak widget (#103): Glance over RemoteViews, so the launcher draws it with no app process.
    implementation(libs.glance.appwidget)
    // Bundled (on-device) model: the face check never sends the photo anywhere (design doc, photo privacy).
    implementation(libs.mlkit.face.detection)
    // Crash + non-fatal reports (always on, D17) and Analytics events under UMP consent (Consent Mode v2, R3-7).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.analytics)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.kotlin.test.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.glance.appwidget.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    // Accessibility Test Framework checks (the Accessibility Scanner's engine) in AccessibilityChecksTest (#14).
    androidTestImplementation(libs.androidx.compose.ui.test.junit4.accessibility)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// The Crashlytics plugin makes the mapping upload task but doesn't hang it on the App Bundle: every release AAB
// uploads its R8 mapping, so the Crashlytics Console shows readable stack traces (#12). Needs network.
tasks.matching { it.name == "bundleRelease" }.configureEach { finalizedBy("uploadCrashlyticsMappingFileRelease") }

// Real ads (T34): a release can never ship with test ads or no ads. Hung on the release variant's first task, so
// bundleRelease and assembleRelease fail in seconds, before R8; debug builds and connected tests never run it.
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(":shared:validateReleaseAdIds") }

// The founder clip tool (T47) lives in src/debug: the release merged manifest must not name it. Hung on the App Bundle,
// so the verification line's bundleRelease runs it.
abstract class CheckNoClipsTask : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @TaskAction
    fun check() {
        val file = manifest.get().asFile
        if ("Clips" in file.readText()) throw GradleException("The release manifest names the debug Clips screen (T47): $file")
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        tasks.register<CheckNoClipsTask>("checkReleaseManifestNoClips") {
            group = "verification"
            description = "Fails when the release merged manifest names the debug Clips screen (T47)."
            manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
        }
    }
}
tasks.matching { it.name == "bundleRelease" || it.name == "assembleRelease" }.configureEach { dependsOn("checkReleaseManifestNoClips") }

// The copy tests (XmlStrings) read the strings files from disk: editing a word must rerun them (T63).
tasks.withType<Test>().configureEach {
    inputs.dir("../composeApp/src/commonMain/composeResources/files/strings").withPathSensitivity(PathSensitivity.RELATIVE)
}
