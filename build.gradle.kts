plugins {
    kotlin("jvm") version "2.3.20"
    id("org.graalvm.buildtools.native") version "0.10.6"
    application
}

repositories {
    mavenCentral()
}

// Toggle the clikt version here:
//   "5.1.0" -> native image segfaults at runtime when launched from a TTY
//   "4.4.0" -> works fine
val cliktVersion = providers.gradleProperty("cliktVersion").getOrElse("5.1.0")

dependencies {
    implementation("com.github.ajalt.clikt:clikt:$cliktVersion")
}

// CliktCommand.main(args) was a member function in clikt 4.x and was moved
// to a top-level extension function in clikt 5.x. The two source dirs hold
// version-appropriate implementations of `runCli`; only one is compiled.
sourceSets.main {
    kotlin.srcDir(if (cliktVersion.startsWith("5")) "src/main5/kotlin" else "src/main4/kotlin")
}

application {
    mainClass.set("MainKt")
}

kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
        nativeImageCapable.set(true)
    }
}

graalvmNative {
    binaries {
        named("main") {
            imageName.set("repro")
            mainClass.set("MainKt")

            javaLauncher.set(javaToolchains.launcherFor {
                languageVersion.set(JavaLanguageVersion.of(21))
                nativeImageCapable.set(true)
            })

            buildArgs.add("--no-fallback")
            buildArgs.add("-H:+ReportExceptionStackTraces")

            verbose.set(true)
        }
    }

    metadataRepository {
        enabled.set(true)
    }
}
