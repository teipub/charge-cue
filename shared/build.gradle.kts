plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvm()
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.macosUi)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.coroutinesCore)
            implementation(libs.kotlinx.serializationJson)
        }
        jvmMain.dependencies {
            // macOS 네이티브 알림(UNUserNotificationCenter, JNI). 앱 번들 밖에서는 isAvailable=false.
            implementation(libs.nucleus.notificationMacos)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutinesTest)
        }
    }
}

// M1 수집 PoC: 현재 OS의 블루투스 배터리 수집 결과를 콘솔에 출력한다.
// 사용법: ./gradlew :shared:probe [-PprobeArgs="--dump build/probe"]
val jvmMainCompilation = kotlin.jvm().compilations.getByName("main")
tasks.register<JavaExec>("probe") {
    group = "verification"
    description = "현재 OS의 블루투스 기기 배터리 수집 결과를 출력한다."
    dependsOn(jvmMainCompilation.compileTaskProvider)
    classpath = files(jvmMainCompilation.output.allOutputs, jvmMainCompilation.runtimeDependencyFiles)
    mainClass.set("io.teipub.chargecue.probe.ProbeKt")
    workingDir = rootDir
    args(providers.gradleProperty("probeArgs").map { it.split(" ").filter(String::isNotBlank) }.getOrElse(emptyList()))
}
