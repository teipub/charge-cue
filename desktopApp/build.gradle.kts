import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "io.teipub.chargecue.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "ChargeCue"
            // XML 파싱(ioreg plist), 로깅에 필요한 JDK 모듈
            modules("java.xml", "java.logging")
            packageVersion = "1.0.0"

            macOS {
                bundleID = "io.teipub.chargecue"
                // Dock 아이콘 없이 메뉴바에만 상주
                infoPlist { extraKeysRawXml = "<key>LSUIElement</key><true/>" }
            }
            windows {
                menuGroup = "ChargeCue"
                upgradeUuid = "8f2a9c10-4b3e-4d1a-9f8e-123456789abc"
            }
            linux {
                packageName = "charge-cue"
            }
        }
    }
}
