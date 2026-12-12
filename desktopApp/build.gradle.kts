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
            packageName = "io.teipub.chargecue"
            packageVersion = "1.0.0"

            macOS {
                bundleID = "io.teipub.chargecue"
                // Dock에 아이콘을 숨기고 상단 트레이 전용 앱으로 동작하게 하려면 아래 주석 해제
                // infoPlist { extraKeysRawXml = "<key>LSUIElement</key><true/>" }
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
