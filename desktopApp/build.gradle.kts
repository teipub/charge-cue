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

}

// compose-macos-ui가 전이 의존하는 decorated-window-tao는 Dispatchers.Main을 tao 이벤트 루프로 가로채
// (MainDispatcherFactory 서비스 등록) Compose/AWT 창에서 "must be called on the main thread" 예외를 낸다.
// 우리는 MacosDecoratedWindow를 쓰지 않고 기존 Compose Window를 쓰므로 제외한다.
configurations.configureEach {
    exclude(group = "dev.nucleusframework", module = "nucleus.decorated-window-tao")
}

// 버전: CI는 -PappVersion=<base>.<run_number>로 주입, 로컬 기본값은 appVersionBase + ".0"
val appVersion: String = providers.gradleProperty("appVersion")
    .orElse(providers.gradleProperty("appVersionBase").map { "$it.0" })
    .get()
// jpackage 제약: macOS MAJOR>=1, MSI MAJOR/MINOR<=255, PATCH<=65535
require(Regex("""([1-9]\d{0,2})\.(\d{1,3})\.(\d{1,5})""").matchEntire(appVersion)?.destructured
    ?.let { (major, minor, patch) -> major.toInt() <= 255 && minor.toInt() <= 255 && patch.toInt() <= 65535 } == true) {
    "appVersion은 MAJOR.MINOR.PATCH 숫자 형식이어야 합니다 (MAJOR>=1, MAJOR/MINOR<=255, PATCH<=65535): '$appVersion'"
}

compose.desktop {
    application {
        mainClass = "io.teipub.chargecue.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "ChargeCue"
            // XML 파싱(ioreg plist), 로깅, 그리고 suggestRuntimeModules가 제안한 모듈(코루틴 등)
            modules("java.xml", "java.logging", "java.instrument", "jdk.unsupported")
            packageVersion = appVersion

            macOS {
                bundleID = "io.teipub.chargecue"
                iconFile.set(project.file("icons/icon.icns"))
                // Dock 아이콘 없이 메뉴바에만 상주
                infoPlist { extraKeysRawXml = "<key>LSUIElement</key><true/>" }
            }
            windows {
                menuGroup = "ChargeCue"
                iconFile.set(project.file("icons/icon.ico"))
                // 업그레이드 식별용 UUID. 절대 바꾸지 말 것(바꾸면 기존 설치본을 업그레이드하지 못함)
                upgradeUuid = "A27C65D9-E159-4CE8-9B62-D98B51FB13ED"
            }
            linux {
                packageName = "charge-cue"
                iconFile.set(project.file("icons/icon.png"))
            }
        }

        // 릴리스 빌드: ProGuard로 미사용 클래스를 제거해 설치 파일 크기를 줄인다.
        // 난독화는 끄고(스택 트레이스·로거 이름 유지) 축소(shrink)만 한다.
        buildTypes.release.proguard {
            isEnabled.set(true)
            obfuscate.set(false)
            configurationFiles.from(project.file("proguard-rules.pro"))
        }
    }
}
