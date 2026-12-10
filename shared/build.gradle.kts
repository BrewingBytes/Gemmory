import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

kotlin {
    jvmToolchain(17)
    // #163: a new warning fails the build, so the list stays empty (workflow.md).
    compilerOptions { allWarningsAsErrors.set(true) }

    android {
        namespace = "com.brewingbytes.gemmory.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        // Runs commonTest on the Android host too, so ART-only issues in shared code show up in CI.
        withHostTest {}
    }

    // Host JVM target: runs commonTest fast on CI and hosts build-time tools (converter goldens, starter grid).
    jvm()

    // iOS (T59, eng D1): the same logic on iPhone. Apple-silicon Macs only, so no iosX64. Linux CI skips these
    // targets (kotlin.native.ignoreDisabledTargets in gradle.properties); they are built and tested on a Mac (docs/agents/workflow.md).
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        // Local dates and time zones for the daily ledger and ad caps (midnight, DST). Pure Kotlin.
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

/**
 * AGENTS.md: `shared/src/commonMain` is pure Kotlin. Fails on any `android.*` or `java.*` import
 * or fully qualified use, so a violation breaks `check` and `allTests` (and therefore CI).
 */
abstract class CheckCommonMainPurity : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun run() {
        val banned = Regex("""(^|[^\w.])(android|java)\.\w""")
        val violations = sources.files.sortedBy { it.path }.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                val code = line.substringBefore("//").trim()
                if (code.startsWith("*") || code.startsWith("/*")) return@mapIndexedNotNull null
                if (banned.containsMatchIn(code)) "${file.path}:${i + 1}: $line" else null
            }
        }
        report.get().asFile.writeText(violations.joinToString("\n"))
        if (violations.isNotEmpty()) {
            throw GradleException(
                "shared/src/commonMain must stay pure Kotlin (no android.* / java.*; it also builds for iOS):\n" +
                    violations.joinToString("\n"),
            )
        }
    }
}

val checkCommonMainPurity = tasks.register<CheckCommonMainPurity>("checkCommonMainPurity") {
    group = "verification"
    description = "Fails on android.* / java.* imports under shared/src/commonMain."
    sources.from(fileTree("src/commonMain") { include("**/*.kt") })
    report.set(layout.buildDirectory.file("reports/commonMainPurity.txt"))
}

tasks.named("check") { dependsOn(checkCommonMainPurity) }
tasks.named("allTests") { dependsOn(checkCommonMainPurity) }

// Golden files are test inputs, so editing them must invalidate a cached jvmTest result.
tasks.named<Test>("jvmTest") {
    inputs.dir("src/jvmTest/fixtures").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("src/jvmTest/goldens").withPathSensitivity(PathSensitivity.RELATIVE)
    // BundledGridToolTest pins the shipped starter grid's CRC.
    inputs.dir("../composeApp/src/commonMain/composeResources/files/pictures").withPathSensitivity(PathSensitivity.RELATIVE)
    // GlyphCheckTest (T49, eng O-E6): every language's strings against the fonts that draw them, and the store listings.
    inputs.dir("../composeApp/src/commonMain/composeResources/files/strings").withPathSensitivity(PathSensitivity.RELATIVE)
    // MusicFilesTest (T63): the shared music and its provenance rows.
    inputs.dir("../composeApp/src/commonMain/composeResources/files/music").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file("../tools/sounds/PROVENANCE.md").withPathSensitivity(PathSensitivity.RELATIVE)
    // IosStringsTest: the generated iOS InfoPlist.xcstrings is up to date.
    inputs.file("../iosApp/iosApp/InfoPlist.xcstrings").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../composeApp/src/commonMain/composeResources/font").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../tools/store/listing").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../tools/store/fonts").withPathSensitivity(PathSensitivity.RELATIVE)
    // The drafted translated titles for the live catalog (T49 X4) against pictures/v1.
    inputs.dir("../tools/remote/titles").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file("../pictures/v1/catalog.json").withPathSensitivity(PathSensitivity.RELATIVE)
}

/** Regenerates the 27 converter goldens (+ review PNGs). Only after an intended converter change (eng D19). */
tasks.register<Test>("updateConverterGoldens") {
    group = "verification"
    description = "Rewrites shared/src/jvmTest/goldens from the current converter output."
    val jvmTest = tasks.named<Test>("jvmTest")
    testClassesDirs = jvmTest.get().testClassesDirs
    classpath = jvmTest.get().classpath
    filter { includeTestsMatching("*ConverterGoldenTest") }
    systemProperty("gemmory.updateGoldens", "true")
    outputs.upToDateWhen { false }
}

/**
 * Freezes a bundled picture's grid (design D13, eng D11): converts the source once, at build time, and writes a
 * GridCodec file that the app ships and never re-converts. Only for new pictures: re-freezing a shipped one changes
 * its grid CRC and orphans saves made on it. Defaults freeze the starter picture.
 */
tasks.register<JavaExec>("freezeBundledGrid") {
    group = "build"
    description = "Converts a bundled picture's source image once and writes its frozen grid asset."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("com.brewingbytes.gemmory.tools.BundledGridTool")
    val root = rootProject.layout.projectDirectory
    args(
        root.file(providers.gradleProperty("source").getOrElse("tools/bundled/starter-starry-night.jpg")).asFile.path,
        providers.gradleProperty("spec").getOrElse("starter-3:4"),
        providers.gradleProperty("focus").getOrElse("0.2"),
        root.file(providers.gradleProperty("out").getOrElse("composeApp/src/commonMain/composeResources/files/pictures/starter.gmrg")).asFile.path,
        root.file(providers.gradleProperty("review").getOrElse("tools/bundled/starter.review.png")).asFile.path,
    )
}

/**
 * Remote pictures (#43): publish one into `pictures/v1/` (freeze, CRC + SHA-256, catalog entry, Ed25519 signature, the
 * app's own checks, provenance row), or withdraw one; `setRemoteTitles` sets translated titles (T49). The signing key path comes from `-PsigningKey=` or
 * `remotePictures.signingKey` in local.properties; the key itself is never in a repo. README → Publishing remote pictures.
 */
/** The tool's `key=value` arguments, read when the task is configured (tracked by the configuration cache). */
fun remoteToolArgs(mode: String): List<String> {
    val root = rootProject.layout.projectDirectory
    val local = Properties().apply {
        providers.fileContents(root.file("local.properties")).asText.orNull?.let { load(it.reader()) }
    }
    fun p(name: String) = providers.gradleProperty(name).orNull
    return listOf(
        "mode=$mode",
        "dir=${root.dir("pictures/v1").asFile.path}",
        "bundled=${root.dir("composeApp/src/commonMain/composeResources/files/pictures").asFile.path}",
        "provenanceFile=${root.file("tools/remote/PROVENANCE.md").asFile.path}",
        "reviewDir=${root.dir("tools/remote").asFile.path}",
        // T49: translated titles the bundled fonts can't draw are warned about (they still show, in the phone's font).
        "fonts=${root.dir("composeApp/src/commonMain/composeResources/font").asFile.path}",
        "titles=${p("titles")?.let { root.file(it).asFile.path }.orEmpty()}",
        "signingKey=${p("signingKey") ?: local.getProperty("remotePictures.signingKey").orEmpty()}",
        // Left out, the tool stamps the lowest app that reads the picture right (D14, T44).
        "minAppVersion=${p("minAppVersion").orEmpty()}",
        "id=${p("id").orEmpty()}",
        "minAndroidVersionCode=${p("minAndroidVersionCode").orEmpty()}",
        "adRules=${p("adRules").orEmpty()}",
        "adsOff=${p("adsOff").orEmpty()}",
        "title=${p("title").orEmpty()}",
        "source=${p("source")?.let { root.file(it).asFile.path }.orEmpty()}",
        "spec=${p("spec").orEmpty()}",
        "focus=${p("focus") ?: "0.5"}",
        "colors=${p("colors") ?: "standard"}",
        "availableFrom=${p("availableFrom").orEmpty()}",
        "locked=${p("locked") ?: "true"}",
        "provenance=${p("provenance").orEmpty()}",
        "contentChecked=${p("contentChecked").orEmpty()}",
    )
}

listOf(
    "publishRemotePicture" to "publish",
    "withdrawRemotePicture" to "withdraw",
    "setRemoteTitles" to "titles",
    "setMinAndroidVersion" to "minAndroid",
    "setAdRules" to "adRules",
    "setAdsOff" to "adsOff",
).forEach { (taskName, mode) ->
    tasks.register<JavaExec>(taskName) {
        group = "build"
        description = when (mode) {
            "publish" -> "Freezes, signs and adds a remote picture to pictures/v1 (#43)."
            "withdraw" -> "Removes a remote picture from pictures/v1 and re-signs the catalog (#43)."
            "minAndroid" -> "Sets the lowest Android versionCode allowed to play (-PminAndroidVersionCode=<n>, 0 clears) and re-signs the catalog (1.0.10)."
            "adRules" -> "Sets the interstitial rules phones use (-PadRules=classic|new; classic is the rollback) and re-signs the catalog (ad-moments)."
            "adsOff" -> "Turns 1.1.2 ad placements off (-PadsOff=halfway,canvas_open,banner or none) and re-signs the catalog (ad-placements)."
            else -> "Sets translated titles (-Ptitles=<titles.csv>) of published pictures and collections, and re-signs the catalog (T49)."
        }
        val jvmMain = kotlin.jvm().compilations.getByName("main")
        dependsOn(jvmMain.compileTaskProvider)
        classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
        mainClass.set("com.brewingbytes.gemmory.tools.RemotePictureTool")
        args(remoteToolArgs(mode))
    }
}

/**
 * The picture pipeline (T44). `splitPictureSheet` cuts one ChatGPT sheet into its six tiles to look at before the CSV is
 * filled; `publishPictureBatch` publishes a batch folder (sheets + batch.csv) in one signed catalog; `checkDropCalendar`
 * fails when fewer than 7 days of drops are scheduled (the daily CI job). README → Publishing a batch of pictures.
 */
/** The iOS app's InfoPlist.xcstrings from the app's strings files (T63); IosStringsTest fails when it's stale. */
tasks.register<JavaExec>("generateIosStrings") {
    group = "build"
    description = "Writes iosApp/iosApp/InfoPlist.xcstrings from composeApp's strings files (T63)."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("com.brewingbytes.gemmory.tools.IosStrings")
    val root = rootProject.layout.projectDirectory
    args(
        root.dir("composeApp/src/commonMain/composeResources/files/strings").asFile.path,
        root.file("iosApp/iosApp/InfoPlist.xcstrings").asFile.path,
    )
}

tasks.register<JavaExec>("splitPictureSheet") {
    group = "build"
    description = "Splits a 2×3 picture sheet into six tile images (T44)."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("com.brewingbytes.gemmory.tools.SheetSplitter")
    val root = rootProject.layout.projectDirectory
    args(
        providers.gradleProperty("sheet").orNull?.let { root.file(it).asFile.path }.orEmpty(),
        providers.gradleProperty("ratio").getOrElse("1:1"),
        root.dir(providers.gradleProperty("out").getOrElse("shared/build/sheet-tiles")).asFile.path,
    )
}

tasks.register<JavaExec>("publishPictureBatch") {
    group = "build"
    description = "Splits, freezes, checks, signs and publishes a batch of remote pictures to pictures/v1 (T44)."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("com.brewingbytes.gemmory.tools.PictureBatch")
    val root = rootProject.layout.projectDirectory
    val batch = providers.gradleProperty("batch").orNull
    args(
        remoteToolArgs("batch") + listOf(
            "batch=${batch?.let { root.dir(it).asFile.path }.orEmpty()}",
            "previewDir=${layout.buildDirectory.dir("picture-batch/${batch?.trimEnd('/')?.substringAfterLast('/').orEmpty()}").get().asFile.path}",
        ),
    )
}

/**
 * Store listings (T49 X2): the five phone screenshots `StoreScreenshots` captured in a language, captioned per listing
 * locale from `tools/store/listing/<locale>/captions.txt`. `-Pshots=<folder of store-*.png>` (default
 * `build/store-shots`), `-Plocale=de-DE` for one locale (default every locale whose shots are there). README → Store listings.
 */
tasks.register<JavaExec>("frameStoreShots") {
    group = "build"
    description = "Captions the Play listing screenshots per locale (T49)."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("com.brewingbytes.gemmory.tools.StoreFrames")
    val root = rootProject.layout.projectDirectory
    args(
        "shots=${root.dir(providers.gradleProperty("shots").getOrElse("build/store-shots")).asFile.path}",
        "listing=${root.dir("tools/store/listing").asFile.path}",
        "fonts=${root.dir("composeApp/src/commonMain/composeResources/font").asFile.path}",
        "staticFonts=${root.dir("tools/store/fonts").asFile.path}",
        "out=${root.dir("build/store-frames").asFile.path}",
        "locale=${providers.gradleProperty("locale").getOrElse("")}",
    )
}

/**
 * Real ads (T34): fails when the release AdMob IDs (`gemmory.admob.*` in gradle.properties) are missing, blank or
 * Google's test publisher. `:androidApp:bundleRelease` and `assembleRelease` depend on it; debug builds don't.
 */
tasks.register<JavaExec>("validateReleaseAdIds") {
    group = "verification"
    description = "Fails on missing or test AdMob IDs for the release build (T34)."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("com.brewingbytes.gemmory.tools.ReleaseAdIdsTool")
    args(listOf(
        "gemmory.admob.appId", "gemmory.admob.rewardedUnit", "gemmory.admob.interstitialUnit",
        // The 1.0.7 ad spots' own units (ad-spots CEO D2).
        "gemmory.admob.bonusUnit", "gemmory.admob.giftUnit", "gemmory.admob.againUnit", "gemmory.admob.rewardedInterstitialUnit",
        // The 1.1.2 placements (ad-placements.md).
        "gemmory.admob.halfwayUnit", "gemmory.admob.canvasOpenUnit", "gemmory.admob.galleryBannerUnit",
    ).map {
        providers.gradleProperty(it).getOrElse("")
    })
}

tasks.register<JavaExec>("checkDropCalendar") {
    group = "verification"
    description = "Fails when the published catalog has fewer than 7 days of drops ahead (T44)."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath = files(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("com.brewingbytes.gemmory.tools.DropCalendar")
    args(rootProject.layout.projectDirectory.dir("pictures/v1").asFile.path)
}

// T60: CI pins the iOS simulator (device and runtime) by passing its UDID; locally Kotlin picks one.
providers.gradleProperty("gemmory.iosSimulator").orNull?.let { simulator ->
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
        device.set(simulator)
    }
}
