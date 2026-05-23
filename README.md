# build-conventions

Shared Gradle convention plugins for all Android repositories in the organisation.  
Centralises `compileSdk`, `minSdk`, Java/Kotlin targets, lint, JaCoCo, Dokka, and SonarQube configuration so individual repos stay clean.

---

## Available plugins

| Plugin ID | What it configures |
|---|---|
| `slab.android.application` | AGP application defaults — compileSdk 36, minSdk 24, Java/Kotlin 11, debug unit-test coverage |
| `slab.android.library` | Same defaults for library modules + `consumerProguardFiles` |
| `slab.lint` | `warningsAsErrors`, XML + HTML reports, `lint-baseline.xml` |
| `slab.jacoco` | Registers `jacocoTestReport` task (XML + HTML) wired to `testDebugUnitTest` |
| `slab.dokka` | KDoc HTML docs via Dokka → `build/docs/html` |
| `slab.sonar` | Wires JaCoCo XML + lint XML paths into SonarQube properties |

---

## Setup

### Step 1 — Add the plugin repository

In the consuming repo's **`settings.gradle.kts`**, add the registry **before** any other plugin repositories:

#### Option A — GitHub Packages (org-private)

```kotlin
pluginManagement {
    repositories {
        maven {
            name = "BuildConventions"
            url = uri("https://maven.pkg.github.com/SLAB/build-conventions")
            credentials {
                // Local dev: put gpr.user / gpr.key in ~/.gradle/gradle.properties
                // CI: GITHUB_ACTOR / GITHUB_TOKEN are injected automatically
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR")).get()
                password = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN")).get()
            }
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
```

Add credentials to `~/.gradle/gradle.properties` on developer machines (never commit this file):

```properties
gpr.user=your-github-username
gpr.key=ghp_xxxxxxxxxxxxxxxxxxxx   # Personal Access Token with read:packages scope
```

#### Option B — Artifactory

```kotlin
pluginManagement {
    repositories {
        maven {
            name = "Artifactory"
            url = uri("https://artifactory.your-org.com/artifactory/plugins-release")
            credentials {
                username = providers.environmentVariable("ARTIFACTORY_USER").orNull
                password = providers.environmentVariable("ARTIFACTORY_PASSWORD").orNull
            }
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
```

#### Option C — Maven Central

No extra repository block needed — the plugins are resolvable from the standard `mavenCentral()` entry.

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
```

---

### Step 2 — Declare the version in your version catalog

In **`gradle/libs.versions.toml`**:

```toml
[versions]
build-conventions = "1.0.0"

[plugins]
slab-android-application = { id = "slab.android.application", version.ref = "build-conventions" }
slab-android-library     = { id = "slab.android.library",     version.ref = "build-conventions" }
slab-lint                = { id = "slab.lint",                version.ref = "build-conventions" }
slab-jacoco              = { id = "slab.jacoco",              version.ref = "build-conventions" }
slab-dokka               = { id = "slab.dokka",               version.ref = "build-conventions" }
slab-sonar               = { id = "slab.sonar",               version.ref = "build-conventions" }
```

---

### Step 3 — Apply in your modules

#### Android application module (`app/build.gradle.kts`)

```kotlin
plugins {
    alias(libs.plugins.slab.android.application)
    alias(libs.plugins.slab.lint)
    alias(libs.plugins.slab.jacoco)
    alias(libs.plugins.slab.sonar)     // optional — apply at root if scanning all modules
    alias(libs.plugins.kotlin.compose) // if the app uses Compose
}

android {
    namespace = "com.example.myapp"

    defaultConfig {
        applicationId = "com.example.myapp"
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}
```

#### Android library module (`library/build.gradle.kts`)

```kotlin
plugins {
    alias(libs.plugins.slab.android.library)
    alias(libs.plugins.slab.lint)
    alias(libs.plugins.slab.dokka)
    alias(libs.plugins.slab.jacoco)
    alias(libs.plugins.slab.sonar)     // optional
}

android {
    namespace = "com.example.mylibrary"
}

dependencies {
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
```

---

## Plugin reference

### `slab.android.application` / `slab.android.library`

These apply the Android + Kotlin plugins and set org-wide defaults so you never have to repeat them:

| Setting | Value |
|---|---|
| `compileSdk` | 36 |
| `minSdk` | 24 |
| `targetSdk` | 36 (app only) |
| `sourceCompatibility` | Java 11 |
| `targetCompatibility` | Java 11 |
| Kotlin `jvmTarget` | 11 |
| `enableUnitTestCoverage` | `true` (debug build type) |

Override any value in the consuming module's `android { }` block — the convention plugin runs first.

---

### `slab.lint`

Configures Android lint across both app and library modules:

```
warningsAsErrors   = true
abortOnError       = false
checkReleaseBuilds = true
xmlReport          = true   → build/reports/lint-results-debug.xml
htmlReport         = true   → build/reports/lint-results-debug.html
baseline           = lint-baseline.xml
```

To generate a baseline (suppress existing issues before enforcing going forward):

```bash
./gradlew :module:lintDebug -Dlint.baselines.continue=true
```

---

### `slab.jacoco`

Registers a `jacocoTestReport` task that depends on `testDebugUnitTest`.

```bash
./gradlew :module:jacocoTestReport
```

Reports are written to:
- `build/reports/jacoco/jacocoTestReport/html/index.html`
- `build/reports/jacoco/jacocoTestReport/jacocoTestReport.xml`

The XML path is what `slab.sonar` reads automatically.

---

### `slab.dokka`

Applies Dokka and configures the `dokkaHtml` task:

```bash
./gradlew :module:dokkaHtml
```

Output: `build/docs/html/index.html`

---

### `slab.sonar`

Applies `org.sonarqube` and pre-wires:

| Property | Value |
|---|---|
| `sonar.sources` | `src/main` |
| `sonar.tests` | `src/test,src/androidTest` |
| `sonar.coverage.jacoco.xmlReportPaths` | `build/reports/jacoco/…/jacocoTestReport.xml` |
| `sonar.android.lint.report` | `build/reports/lint-results-debug.xml` |

Required properties (pass via `gradle.properties` or CI environment):

```properties
sonar.host.url=https://sonarcloud.io
sonar.token=your_sonar_token
sonar.organization=your-org-name    # SonarCloud only
```

Run analysis:

```bash
./gradlew :module:sonar
```

---

## Releasing a new version

### Via GitHub Actions (recommended)

Tag the commit with the new version — the `publish.yml` workflow publishes to GitHub Packages automatically:

```bash
git tag v1.1.0
git push origin v1.1.0
```

The tag name must start with `v`. The workflow strips the prefix and passes `VERSION_NAME=1.1.0` to Gradle.

### Manually (local publish to GitHub Packages)

```bash
export GITHUB_ACTOR=your-github-username
export GITHUB_TOKEN=ghp_xxxxxxxxxxxxxxxxxxxx
./gradlew :convention:publish -PVERSION_NAME=1.1.0
```

### Manually (local Maven repository — for testing)

```bash
./gradlew :convention:publishToMavenLocal -PVERSION_NAME=1.1.0-LOCAL
```

Consuming repos can then resolve from `mavenLocal()` during development.

---

## Local development (without publishing)

If you are working on the plugins themselves and want to test changes in a consuming repo without publishing, use a **composite build**:

In the consuming repo's `settings.gradle.kts`:

```kotlin
pluginManagement {
    // Remove or comment out the maven { ... } repository block
    includeBuild("../build-conventions")   // relative path to local clone
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
```

Remove the version from the plugin declarations (version is not needed with composite builds):

```kotlin
// libs.versions.toml — remove version.ref for slab-* plugins
slab-android-library = { id = "slab.android.library" }
```

---

## Versioning

This project follows [Semantic Versioning](https://semver.org/):

- **Patch** (`1.0.x`) — bug fixes, no API changes
- **Minor** (`1.x.0`) — new plugin options or new plugins; backwards compatible
- **Major** (`x.0.0`) — breaking changes to defaults (e.g. bumping `minSdk`, dropping a plugin)

Bump `VERSION_NAME` in `gradle.properties` before tagging.

---

## Project structure

```
build-conventions/
├── convention/
│   ├── build.gradle.kts                         ← plugin declarations + publishing
│   └── src/main/kotlin/com/slab/convention/
│       ├── AndroidApplicationConventionPlugin.kt
│       ├── AndroidLibraryConventionPlugin.kt
│       ├── LintConventionPlugin.kt
│       ├── JacocoConventionPlugin.kt
│       ├── DokkaConventionPlugin.kt
│       └── SonarConventionPlugin.kt
├── gradle/
│   ├── libs.versions.toml                       ← build-tool versions (AGP, Kotlin, Sonar, Dokka)
│   └── wrapper/gradle-wrapper.properties
├── .github/
│   ├── dependabot.yml
│   └── workflows/
│       ├── check.yml                            ← builds on every PR / push to main
│       └── publish.yml                          ← publishes on v* tag push
├── gradle.properties                            ← GROUP, VERSION_NAME
└── settings.gradle.kts
```
