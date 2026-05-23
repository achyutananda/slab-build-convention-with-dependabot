# Sharing Gradle Convention Plugins Across Repos

> A practical guide to distributing Android convention plugins — from zero-infra submodules to proper artifact registries.

---

## Table of Contents

- [Overview](#overview)
- [Quick Comparison](#quick-comparison)
- [Approaches](#approaches)
    - [1. Git Submodule + includeBuild](#1-git-submodule--includebuild)
    - [2. GitHub Packages (Maven)](#2-github-packages-maven)
    - [3. Raw GitHub Repo as Maven](#3-raw-github-repo-as-maven)
    - [4. JFrog Artifactory (Free Tier)](#4-jfrog-artifactory-free-tier)
    - [5. Maven Central](#5-maven-central)
    - [6. AWS CodeArtifact / Google Artifact Registry](#6-aws-codeartifact--google-artifact-registry)
- [Decision Flow](#decision-flow)
- [Recommendation](#recommendation)

---

## Overview

If you've standardised your Android builds with convention plugins, the next question is almost always: _how do I share these across multiple repos without copy-pasting?_

There's no single right answer. The best distribution mechanism depends on your team size, your cloud provider, whether your plugin is internal or open source, and how much ops overhead you're willing to tolerate. This guide walks through six practical options so you can choose confidently.

> **Golden rule:** Pick the mechanism that matches your team's _existing_ infrastructure. The fanciest solution you won't maintain is worse than the simplest one you will.

---

## Quick Comparison

| Approach | Cost | Auth Needed | Dependabot | Complexity | Best For |
|---|---|---|---|---|---|
| Git Submodule | Free | No | ✅ `gitsubmodule` | Low | Zero infra teams |
| GitHub Packages | Free* | Yes (PAT) | ✅ `gradle` | Low | GitHub-native teams |
| Raw GitHub Repo | Free | Yes (PAT) | ✅ `gradle` | Medium | Free Maven alternative |
| JFrog Free Tier | Free* | Yes | ✅ `gradle` | Medium | Proper artifact server |
| Maven Central | Free | No | ✅ `gradle` | High | Open source plugins only |
| AWS/GCP Registry | ~Free | Yes (IAM) | ✅ `gradle` | Medium | Cloud-native teams |

_\* Free within limits_

---

## Approaches

### 1. Git Submodule + `includeBuild`

**Cost:** Free &nbsp;|&nbsp; **Infra:** None &nbsp;|&nbsp; **Best for:** Small-medium teams, zero setup

Clone the plugin repo inside your app repo as a submodule, then wire it into the build via `includeBuild`. Gradle treats it as a local composite build — no publishing step, no artifact server required.

```bash
git submodule add https://github.com/myorg/build-conventions.git build-logic
```

```kotlin
// settings.gradle.kts
pluginManagement {
    includeBuild("build-logic")
}
```

```yaml
# dependabot.yml
updates:
  - package-ecosystem: "gitsubmodule"
    directory: "/"
    schedule:
      interval: "weekly"
```

**Tradeoffs:**
- ✅ Zero infrastructure — nothing to operate or rotate credentials for
- ✅ Works offline, Dependabot compatible via `gitsubmodule` ecosystem
- ⚠️ All consuming repos must run `git submodule update --init` after cloning
- ⚠️ Version pinning is manual without Dependabot

---

### 2. GitHub Packages (Maven)

**Cost:** Free within GH Actions, bandwidth costs outside &nbsp;|&nbsp; **Infra:** None extra &nbsp;|&nbsp; **Best for:** Teams already on GitHub

Publish your plugin jar to GitHub Packages Maven registry. Consuming repos pull it like any other Gradle plugin with a pinned version string. Credentials are managed via PAT or `GITHUB_TOKEN`.

**Publishing** (build-conventions repo):

```kotlin
// build.gradle.kts
publishing {
    repositories {
        maven {
            url = uri("https://maven.pkg.github.com/myorg/build-conventions")
            credentials {
                username = System.getenv("GITHUB_ACTOR")
                password = System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
```

**Consuming** (app repo):

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        maven {
            url = uri("https://maven.pkg.github.com/myorg/build-conventions")
            credentials {
                username = providers.gradleProperty("gpr.user").orNull
                    ?: System.getenv("GITHUB_ACTOR")
                password = providers.gradleProperty("gpr.token").orNull
                    ?: System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
```

```kotlin
// root build.gradle.kts
plugins {
    id("com.myorg.android.library") version "1.0.0" apply false
}
```

```yaml
# dependabot.yml
updates:
  - package-ecosystem: "gradle"
    directory: "/"
    schedule:
      interval: "weekly"
```

**Tradeoffs:**
- ✅ Clean semantic versioning, CI-native, Dependabot `gradle` support
- ✅ No separate infra to operate
- ⚠️ Every developer and CI machine needs a PAT with `read:packages` scope

---

### 3. Raw GitHub Repo as Maven

**Cost:** Completely free &nbsp;|&nbsp; **Infra:** None &nbsp;|&nbsp; **Best for:** Teams wanting free Maven without GitHub Packages setup

Publish artifacts to a local folder, commit that folder to a dedicated `maven-repo` GitHub repo, then consume via the raw content URL.

**Publishing:**

```kotlin
// build-conventions — build.gradle.kts
publishing {
    repositories {
        maven {
            url = uri("${rootProject.buildDir}/maven-output")
        }
    }
}
```

```bash
# After publishing, copy output to maven-repo and push
./gradlew publish
cp -r build/maven-output/* ../maven-repo/
cd ../maven-repo && git add . && git commit -m "publish v1.0.0" && git push
```

**Consuming:**

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        maven {
            url = uri("https://raw.githubusercontent.com/myorg/maven-repo/main")
            credentials(HttpHeaderCredentials::class) {
                name = "Authorization"
                value = "Bearer ${System.getenv("GITHUB_TOKEN")}"
            }
            authentication {
                create<HttpHeaderAuthentication>("header")
            }
        }
    }
}
```

**Tradeoffs:**
- ✅ Completely free, version history lives in Git
- ✅ No GitHub Packages product needed
- ⚠️ Manual publish ceremony (copy + commit + push) is friction at scale

---

### 4. JFrog Artifactory (Free Tier)

**Cost:** Free up to 2GB storage / 10GB transfer &nbsp;|&nbsp; **Infra:** JFrog cloud account &nbsp;|&nbsp; **Best for:** Teams wanting a proper artifact server free of charge

Create a free JFrog cloud instance and use it as a proper Maven artifact server. You get a UI, access control, and retention policies without paying anything within the free tier limits.

**Publishing:**

```kotlin
// build-conventions — build.gradle.kts
publishing {
    repositories {
        maven {
            url = uri("https://myorg.jfrog.io/artifactory/libs-release")
            credentials {
                username = System.getenv("ARTIFACTORY_USER")
                password = System.getenv("ARTIFACTORY_TOKEN")
            }
        }
    }
}
```

**Consuming:**

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        maven {
            url = uri("https://myorg.jfrog.io/artifactory/libs-release")
            credentials {
                username = providers.gradleProperty("artifactory.user").orNull
                    ?: System.getenv("ARTIFACTORY_USER")
                password = providers.gradleProperty("artifactory.token").orNull
                    ?: System.getenv("ARTIFACTORY_TOKEN")
            }
        }
    }
}
```

```kotlin
// root build.gradle.kts
plugins {
    id("com.myorg.android.library") version "1.0.0" apply false
}
```

**Tradeoffs:**
- ✅ Purpose-built artifact server with UI, access control, and retention policies
- ✅ Generous free tier (2GB storage, 10GB/month transfer)
- ⚠️ Requires a JFrog account and separate credential management

---

### 5. Maven Central

**Cost:** Completely free &nbsp;|&nbsp; **Infra:** Sonatype account + GPG key &nbsp;|&nbsp; **Best for:** Open source convention plugins only

Sign and publish to Maven Central via Sonatype. Consuming repos need zero auth configuration — `mavenCentral()` is already in the default repository list for most projects.

**Publishing:**

```kotlin
// build-conventions — build.gradle.kts
plugins {
    `maven-publish`
    signing
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            groupId = "io.github.myorg"
            artifactId = "build-conventions"
            version = "1.0.0"
            pom {
                name.set("Build Conventions")
                description.set("Shared Android convention plugins")
                url.set("https://github.com/myorg/build-conventions")
                licenses { license { name.set("Apache-2.0") } }
                developers { developer { name.set("My Org") } }
                scm { url.set("https://github.com/myorg/build-conventions") }
            }
        }
    }
}

signing {
    sign(publishing.publications["maven"])
}
```

**Consuming (no auth needed):**

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        google()
    }
}
```

```kotlin
// root build.gradle.kts
plugins {
    id("io.github.myorg.android.library") version "1.0.0" apply false
}
```

**Tradeoffs:**
- ✅ Zero auth for consumers — works anywhere, universally discoverable
- ✅ Free, permanent, and highly reliable hosting
- ⚠️ Requires open source license, GPG signing, and proper POM metadata
- ⚠️ Plugin must be public — not suitable for internal business logic

---

### 6. AWS CodeArtifact / Google Artifact Registry

**Cost:** Near free (~cents/month for plugin jars) &nbsp;|&nbsp; **Infra:** AWS or GCP account &nbsp;|&nbsp; **Best for:** Teams already on AWS/GCP

Use your existing cloud provider's managed artifact service. Authentication integrates with IAM, so teams already on AWS or GCP get credential management for free via their existing access control model.

**Consuming (AWS example):**

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        maven {
            url = uri("https://myorg-123456789.d.codeartifact.us-east-1.amazonaws.com/maven/libs-release/")
            credentials(HttpHeaderCredentials::class) {
                name = "Authorization"
                value = "Bearer ${System.getenv("CODEARTIFACT_TOKEN")}"
            }
            authentication {
                create<HttpHeaderAuthentication>("header")
            }
        }
    }
}
```

**Tradeoffs:**
- ✅ IAM-integrated auth — no separate PATs or tokens to manage
- ✅ Near-zero cost for plugin jar sizes
- ✅ Lives inside your existing cloud billing and audit trail
- ⚠️ Only worthwhile if your team already has an AWS or GCP footprint

---

## Decision Flow

```
Is your plugin open source?
 └─ Yes → Maven Central (free, no auth, universal)
 └─ No
     └─ Already on GitHub?
         └─ Yes → Git Submodule (zero infra) or GitHub Packages (cleaner versioning)
         └─ No
             └─ Already on AWS/GCP?
                 └─ Yes → CodeArtifact / Artifact Registry
                 └─ No → JFrog Free Tier (purpose-built, generous free tier)
```

---

## Recommendation

**Start simple.** A Git submodule that works beats a GitHub Packages pipeline that nobody maintains. You can always migrate to a richer solution as the team grows.

Wherever you land, **configure Dependabot from day one** — whether that's the `gitsubmodule` ecosystem for option 1 or the `gradle` ecosystem for options 2–6. Automated dependency PRs will save you from the "we forgot to update the plugin" conversation six months from now.

| If you want… | Use… |
|---|---|
| Absolute zero infra | Git Submodule |
| Clean versioning on GitHub | GitHub Packages |
| Free Maven, no Packages product | Raw GitHub Repo |
| A real artifact server, free | JFrog Free Tier |
| Universal open source distribution | Maven Central |
| Cloud-native auth (AWS/GCP) | CodeArtifact / Artifact Registry |