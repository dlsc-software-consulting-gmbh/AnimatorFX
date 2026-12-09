import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.dlsc.animatorfx"
version = providers.gradleProperty("pluginVersion").getOrElse("1.0-SNAPSHOT")

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

val supportedVariants = mapOf(
    "buildPluginVariants_mac_arm64" to "mac-arm64",
    "buildPluginVariants_mac_x86_64" to "mac-x86_64",
    "buildPluginVariants_windows_x86_64" to "windows-x86_64",
    "buildPluginVariants_linux_x86_64" to "linux-x86_64",
)

tasks.matching { it.name.startsWith("buildPluginVariants_") }.configureEach {
    val variant = supportedVariants[name]
    if (variant == null) {
        enabled = false
    } else {
        doFirst {
            val payload = layout.projectDirectory.dir("native/$variant").asFile
            val java = if (variant.startsWith("windows")) "java.exe" else "java"
            val required = listOf("runtime/bin/$java", "runtime/legal", "editor/AnimatorFX-jdeploy.jar",
                "editor/LICENSE", "editor/NOTICE", "editor/licenses", "editor/javafx", "automation/lib")
            check(required.all { payload.resolve(it).exists() }) {
                "Incomplete native payload for $variant; run tools/assemble_payload.py first"
            }
        }
    }
}

tasks.withType<Zip>().matching { it.name in supportedVariants.keys }.configureEach {
    eachFile {
        if (path.contains("/runtime/bin/") || path.endsWith("/runtime/lib/jspawnhelper")) {
            permissions {
                unix("rwxr-xr-x")
            }
        }
    }
}

tasks.test {
    if (!providers.gradleProperty("nativeIntegration").isPresent) {
        exclude("**/AfxBundledIntegrationTest.class")
    }
}

dependencies {
    intellijPlatform {
        intellijIdea("2026.1")
        testFramework(TestFrameworkType.Platform)
    }
    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "261"
        }
    }
    pluginVerification {
        ides {
            current()
        }
    }
    nativeVariants {
        enabled = true
        mac.arm64.from(layout.projectDirectory.dir("native/mac-arm64"))
        mac.x86_64.from(layout.projectDirectory.dir("native/mac-x86_64"))
        windows.x86_64.from(layout.projectDirectory.dir("native/windows-x86_64"))
        linux.x86_64.from(layout.projectDirectory.dir("native/linux-x86_64"))
    }
}
