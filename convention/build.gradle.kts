plugins {
    `kotlin-dsl`   // includes java-gradle-plugin; enables gradlePlugin { } DSL
    `maven-publish`
    signing
}

group = providers.gradleProperty("GROUP").orElse("com.slab").get()
version = providers.gradleProperty("VERSION_NAME").orElse("0.0.1-SNAPSHOT").get()

dependencies {
    compileOnly(libs.build.android.gradlePlugin)
    compileOnly(libs.build.kotlin.gradlePlugin)
    compileOnly(libs.build.sonar.gradlePlugin)
    compileOnly(libs.build.dokka.gradlePlugin)
}

// ---------------------------------------------------------------------------
// Plugin declarations
// java-gradle-plugin (via kotlin-dsl) automatically generates:
//   - Plugin descriptor in the JAR
//   - Marker artifact: <plugin-id>:<plugin-id>.gradle.plugin:<version>
//     which redirects to com.slab:convention:<version>
// This is what allows consumers to use id("slab.android.library") in plugins {}
// ---------------------------------------------------------------------------
gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "slab.android.application"
            implementationClass = "com.slab.convention.AndroidApplicationConventionPlugin"
            displayName = "Android Application Convention"
            description = "Configures an Android application module with shared defaults (compileSdk 36, minSdk 24, Java/Kotlin 11, debug unit-test coverage)."
            tags = setOf("android", "convention")
        }
        register("androidLibrary") {
            id = "slab.android.library"
            implementationClass = "com.slab.convention.AndroidLibraryConventionPlugin"
            displayName = "Android Library Convention"
            description = "Configures an Android library module with shared defaults."
            tags = setOf("android", "convention")
        }
        register("sonar") {
            id = "slab.sonar"
            implementationClass = "com.slab.convention.SonarConventionPlugin"
            displayName = "SonarQube Convention"
            description = "Wires JaCoCo XML and lint report paths into SonarQube properties."
            tags = setOf("sonar", "quality", "convention")
        }
        register("lint") {
            id = "slab.lint"
            implementationClass = "com.slab.convention.LintConventionPlugin"
            displayName = "Lint Convention"
            description = "Configures Android lint with shared defaults: warningsAsErrors, XML/HTML reports, baseline file."
            tags = setOf("lint", "quality", "convention")
        }
        register("dokka") {
            id = "slab.dokka"
            implementationClass = "com.slab.convention.DokkaConventionPlugin"
            displayName = "Dokka Convention"
            description = "Generates KDoc HTML documentation via Dokka into build/docs/html."
            tags = setOf("dokka", "documentation", "convention")
        }
        register("jacoco") {
            id = "slab.jacoco"
            implementationClass = "com.slab.convention.JacocoConventionPlugin"
            displayName = "JaCoCo Convention"
            description = "Registers a jacocoTestReport task (XML + HTML) wired to testDebugUnitTest."
            tags = setOf("jacoco", "coverage", "testing", "convention")
        }
    }
}

// ---------------------------------------------------------------------------
// Publishing
// ---------------------------------------------------------------------------
publishing {
    repositories {
        // ── GitHub Packages (default) ────────────────────────────────────
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/SLAB/build-conventions")
            credentials {
                username = providers.environmentVariable("GITHUB_ACTOR").orNull
                password = providers.environmentVariable("GITHUB_TOKEN").orNull
            }
        }

        // ── Artifactory (uncomment to enable) ───────────────────────────
        // maven {
        //     name = "Artifactory"
        //     url = uri(providers.environmentVariable("ARTIFACTORY_URL").orElse("").get())
        //     credentials {
        //         username = providers.environmentVariable("ARTIFACTORY_USER").orNull
        //         password = providers.environmentVariable("ARTIFACTORY_PASSWORD").orNull
        //     }
        // }

        // ── Maven Central via OSSRH (uncomment to enable) ────────────────
        // maven {
        //     name = "OSSRH"
        //     url = uri(
        //         if (version.toString().endsWith("SNAPSHOT"))
        //             "https://s01.oss.sonatype.org/content/repositories/snapshots/"
        //         else
        //             "https://s01.oss.sonatype.org/service/local/staging/deploy/maven2/"
        //     )
        //     credentials {
        //         username = providers.environmentVariable("OSSRH_USERNAME").orNull
        //         password = providers.environmentVariable("OSSRH_PASSWORD").orNull
        //     }
        // }
    }

    publications.withType<MavenPublication>().configureEach {
        pom {
            name.set("Build Conventions")
            description.set(providers.gradleProperty("POM_DESCRIPTION"))
            url.set("https://github.com/SLAB/build-conventions")
            licenses {
                license {
                    name.set("The Apache License, Version 2.0")
                    url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                }
            }
            scm {
                connection.set("scm:git:git://github.com/SLAB/build-conventions.git")
                developerConnection.set("scm:git:ssh://github.com/SLAB/build-conventions.git")
                url.set("https://github.com/SLAB/build-conventions")
            }
        }
    }
}

// ── GPG signing (required for Maven Central; optional for GitHub Packages) ──
// Reads GPG_SIGNING_KEY (armored private key) and GPG_SIGNING_PASSWORD from env.
signing {
    val signingKey = providers.environmentVariable("GPG_SIGNING_KEY").orNull
    val signingPassword = providers.environmentVariable("GPG_SIGNING_PASSWORD").orNull
    if (signingKey != null && signingPassword != null) {
        useInMemoryPgpKeys(signingKey, signingPassword)
        sign(publishing.publications)
    }
}
