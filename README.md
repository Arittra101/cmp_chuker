# SCOL Chucker

Kotlin Multiplatform (Android + iOS) network inspector SDK — a debug surface for developers and
testers, not for end users.

## What the inspector gives you

- **A floating bug button that reacts to traffic.** Every captured call flashes a ring around it,
  bumps an unseen counter badge and briefly shows the call itself (`200 GET /todos/1 · 812 ms`) at
  the top of the screen. The button turns red the moment something fails, so a tester sees a broken
  call without opening anything. Drag it anywhere; it snaps to the nearest edge.
- **Search across everything.** The call list filters by url, method, status code **and body
  contents** — the filtering runs in SQLite, so searching an order id inside a 2 MB response is
  still instant. Status chips (`2xx` … `5xx`, `fail`) narrow it further.
- **Bodies as formatted JSON.** Request and response bodies are pretty-printed, syntax-highlighted
  and line-numbered, and every line wraps — nothing is ever read by scrolling sideways. `pretty` /
  `raw` toggles per screen, copy buttons on each section.
- **Requests that never came back are captured too**, with status `FAIL` and the exception message.
- **Export:** `cURL` tab reproduces any call, and the overview copies a plain-text report for a
  bug ticket.

## Modules

| Gradle path | Folder | Description |
|-------------|--------|-------------|
| `:shared` | `chucker-sdk/` | Shared KMP library (Room KMP, Compose UI, Ktor plugin) |
| `:shared-no-op` | `chucker-sdk-no-op/` | Same public API, empty bodies — the release-build stand-in |
| `:sample-app` | `sample-app/` | Compose Multiplatform sample app — shared UI in `commonMain`, thin Android + iOS entry points |

> The library module is **`chucker-sdk`** on disk; Gradle exposes it as **`:shared`** so commands match the usual KMP template.

The sample is the integration reference — it shows exactly what a host app has to write:

```
sample-app/src/
  commonMain/…/SampleApp.kt        ← all the UI, incl. CmpChuckerOverlay()
  androidMain/…/MainApplication.kt ← CmpChucker.init(this)
  androidMain/…/MainActivity.kt    ← setContent { SampleApp() }
  iosMain/…/MainViewController.kt  ← CmpChucker.init(); ComposeUIViewController { SampleApp() }
```

Only `init` is platform-specific — Android has an `Application`, iOS does not, so each entry point does it.

## Build commands

```bash
# Android library (AAR)
./gradlew :shared:assembleDebug

# No-op release variant
./gradlew :shared-no-op:assembleRelease

# Android sample APK
./gradlew :sample-app:assembleDebug

# Publish everything (Android + iOS) — bump libraryVersion in gradle.properties first
./gradlew publish

# Android-only host apps (skips iOS uploads)
./gradlew :shared:publishAndroid
```

### `409 Conflict` on publish

GitHub Packages **rejects re-uploading the same version**. Each target is versioned separately (`shared-iosarm64`, `shared`, etc.).

If publish fails partway, the first targets (often **iOS**) may already be uploaded. **Do not run `publish` again with the same version.**

1. Open `gradle.properties` and bump **`libraryVersion`** (e.g. `1.0.1` → `1.0.2`).
2. Run `./gradlew publish` **once** with the new version.

If only Android is missing and iOS for that version is already on GitHub:

```bash
./gradlew :shared:publishAndroid
```

To confirm what is already published: GitHub → repo **cmp_chuker** → **Packages**.

## iOS

- Open `iosApp/` in Xcode and run the app.
- iOS requires **Kotlin 2.3+** with Compose Multiplatform 1.11 (configured in `gradle/libs.versions.toml`).
- `iosApp` is a thin Swift shell. It builds **`:sample-app`**'s framework (`SampleApp`), not the SDK's:
  - build phase → `./gradlew :sample-app:embedAndSignAppleFrameworkForXcode`
  - `FRAMEWORK_SEARCH_PATHS` → `sample-app/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)`
  - `OTHER_LDFLAGS` → `-framework SampleApp`
  - `ContentView.swift` → `import SampleApp`, wrapping `MainViewControllerKt.MainViewController()`
- The frameworks are **static** (`isStatic = true`), so the app does the final link. No `-lsqlite3` is needed: `androidx.sqlite:sqlite-bundled` compiles SQLite into the binary.
- The SDK's own framework is named **`ChuckerSdk`** (`baseName` in `chucker-sdk/build.gradle.kts`) — relevant only if you consume it directly from Swift.

## Persistence (Room KMP)

Transactions are stored with **Room 2.8.5**, one schema for both platforms:

- `data/db/HttpTransaction.kt` — `@Entity(tableName = "http_transactions")`, also the model the UI renders
- `data/db/ChuckerDao.kt` — `@Dao`; `search()` returns a `Flow` of a light column projection
  ([`TransactionSummary`]) filtered in SQL, plus `observeLatest()` for the floating button and the
  two counters. The list never loads bodies — a single large response would otherwise be copied
  into memory on every insert
- `data/db/ChuckerDatabase.kt` — `@Database` + `@ConstructedBy(ChuckerDatabaseConstructor::class)`; Room's KSP processor generates the `actual` object per target
- `data/db/DatabaseBuilderFactory.*.kt` — the only platform-specific piece: Android resolves `getDatabasePath()`, iOS resolves `NSDocumentDirectory`
- `di/ChuckerModule.kt` — builds the database with `BundledSQLiteDriver()` (same driver on Android and iOS) and `Dispatchers.IO`

Room's compiler runs per KMP target, so the SDK's `build.gradle.kts` wires it up three times:

```kotlin
dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}
```

Schemas are exported to `chucker-sdk/schemas/` — commit them, and bump `version` in `@Database` whenever the table changes. (Schema **2** added `requestBodySize` / `responseBodySize`.)

**Upgrading from an SQLDelight build (≤ 1.0.2):** the database file is now `chucker_room.db`, not `chucker.db`. Room would fail its identity check on the old file and crash the host app, so the names are kept apart; the stale `chucker.db` is simply orphaned and can be deleted. The builder also uses `fallbackToDestructiveMigration(dropAllTables = true)` — captured traffic is disposable, so a schema change wipes the inspector rather than blocking the host app.

## Host app integration (Android)

### 1. Dependency

```kotlin
// settings.gradle.kts — GitHub Packages repo + credentials
// build.gradle.kts
dependencies {
    implementation("com.arittra101:shared:1.0.2")
    implementation("io.ktor:ktor-client-cio:3.5.0") // engine (required; pick cio/darwin/etc.)
}
```

When developing this repo locally: `implementation(projects.shared)`.

### 2. Application — init DB / Koin

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CmpChucker.init(this)
    }
}
```

Register in `AndroidManifest.xml`: `android:name=".MyApp"`.

If you already use Koin:

```kotlin
startKoin {
    androidContext(this@MyApp)
    modules(appModule, CmpChucker.koinModule(this@MyApp))
}
```

### 3. HTTP client — use the SDK client factory

```kotlin
import org.getscol.scol_chuker.createChuckerHttpClient

private val httpClient = createChuckerHttpClient()
// InspectorPlugin is installed automatically
```

Or manually: `HttpClient { install(org.getscol.scol_chuker.plugin.InspectorPlugin) }`.

The plugin captures from Ktor's `Send` hook, which matters twice over:

- the request body is read **after** serialization, so a `setBody(MyDto(…))` is stored as the JSON
  that went on the wire — not as `MyDto(a=1, b=2)`;
- the response is passed on as a *saved* call, so the inspector reading the body cannot steal it
  from your own `bodyAsText()`.

Binary and oversized (> 2 MB) payloads are noted, not copied.

**Important:** `CmpChucker.init()` must run before the first request, or Koin will not be ready.

### 4. UI — floating inspector button

Put it in your root composable — in a Compose Multiplatform app that is `commonMain`, so one line covers both platforms:

```kotlin
setContent {
    MyTheme {
        MyScreen()
        CmpChuckerOverlay()
    }
}
```

### 5. Manifest

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

## Host app integration (iOS)

Same three steps as Android — only `init` differs, because there is no `Context`.

```kotlin
// iosMain — see sample-app/src/iosMain/…/MainViewController.kt
fun MainViewController(): UIViewController {
    CmpChucker.init()                 // ← must run before the first request
    return ComposeUIViewController {
        App()                         // your shared UI, with CmpChuckerOverlay() inside
    }
}
```

HTTP client is identical: `createChuckerHttpClient()`. Add a Ktor engine in `iosMain`: `implementation("io.ktor:ktor-client-darwin:…")`.

If you already use Koin:

```kotlin
startKoin { modules(appModule, CmpChucker.koinModule()) }
```

`CmpChucker.init()` is idempotent and loads into an existing Koin if the host already started one.

**Swift-only hosts:** the SDK's API surface is Compose + Ktor types, which are not exported to Objective-C — drive it from Kotlin and hand Swift a `UIViewController`, as `:sample-app` does.

## Keeping the inspector out of release builds

The inspector is a debug tool: it ships a Compose UI, Room and a bundled SQLite binary, and it
stores every request body on disk. None of that belongs in a release build.

`debugImplementation` alone is not enough — your own code references `CmpChucker`,
`createChuckerHttpClient()` and `CmpChuckerOverlay()`, so the release variant would fail to
compile. That is what **`:shared-no-op`** is for: it declares exactly the same four public
declarations in the same packages, with empty bodies and no dependency on Room, Koin, Compose UI or
SQLite. The release AAR is ~5 KB.

| | `:shared` | `:shared-no-op` |
|---|---|---|
| `CmpChucker.init(context)` / `init()` | opens the database, loads the Koin module | does nothing |
| `createChuckerHttpClient { }` | installs `InspectorPlugin` | plain `HttpClient` |
| `InspectorPlugin` | captures and stores every call | registers no interceptor |
| `CmpChuckerOverlay()` | draws the bug button and inspector | emits nothing |

### Android-only host app

```kotlin
dependencies {
    debugImplementation("org.getscol:shared:1.0.5")
    releaseImplementation("org.getscol:shared-no-op:1.0.5")
}
```

Locally: `debugImplementation(projects.shared)` / `releaseImplementation(projects.sharedNoOp)`.

Nothing else changes — the call sites compile and run against either artifact.

### Compose Multiplatform host app

`commonMain` has no notion of a build type, so the dependency cannot be *declared* per variant —
but it can be *substituted* per variant, because each Android variant resolves through its own
configuration. Keep the dependency where it is and add one block (`:sample-app` does exactly this):

```kotlin
// composeApp/build.gradle.kts
val xcodeRelease = System.getenv("CONFIGURATION") == "Release"

configurations.matching {
    xcodeRelease || (it.name.contains("Release") && !it.name.startsWith("ios"))
}.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("org.getscol:shared"))
            .using(module("org.getscol:shared-no-op:1.0.6"))
            .because("the inspector is a debug tool and must not ship to end users")
    }
}
```

Your own code never changes — `CmpChucker.init(...)`, `createChuckerHttpClient()` and
`CmpChuckerOverlay()` stay in `commonMain` and keep compiling, because the no-op declares the same
API. There is no flag to remember before a release build.

| | picks |
|---|---|
| `assembleDebug` | real inspector |
| `assembleRelease` | no-op |
| Xcode **Debug** / `linkDebugFramework…` from a terminal | real inspector |
| Xcode **Release** (Archive), which sets `CONFIGURATION=Release` | no-op |

Measured on `:sample-app`: the release APK drops to 10 MB from the debug build's 26 MB, with zero
Room or SQLite entries and no `libsqliteJni.so` (~1 MB per ABI). Both iOS compilations succeed
against either module.

Two things the rule depends on:

- **Match `Release` anywhere in the name, not as a prefix.** A host app with product flavors names
  its configurations `qaReleaseCompileClasspath` / `prodReleaseCompileClasspath`; nothing starts
  with `release`, so a prefix test matches *nothing* and ships the inspector with no error. The
  `!startsWith("ios")` guard excludes Kotlin/Native's `iosArm64ReleaseFrameworkExport`, whose
  exported API would otherwise disagree with the single klib classpath the compiler saw.
- **iOS only switches when the build comes from Xcode.** Kotlin/Native resolves a single
  `iosArm64CompileKlibraries` for both build types, so `CONFIGURATION` is the only signal. Building
  a release framework straight from a terminal leaves it unset, and you get the real inspector —
  add `-Pchucker.enabled=false` handling if you need that path covered too.

> `debugImplementation(projects.shared)` / `releaseImplementation(projects.sharedNoOp)` is enough
> for an **Android-only** host, and works even with the calls in `commonMain`, since the Android
> target compiles `commonMain` sources against the variant classpath. It breaks an iOS target:
> Kotlin/Native never sees those Android-only configurations, so every SDK reference in
> `commonMain` goes unresolved.

### Publishing both

`libraryVersion` in `gradle.properties` drives both modules, so publish them together and keep the
versions identical:

```bash
./gradlew :shared:publishAndroid :shared-no-op:publishAndroid
```

## Tests

```bash
./gradlew :shared:testDebugUnitTest
./gradlew :shared:iosSimulatorArm64Test
```
