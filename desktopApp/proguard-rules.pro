# 릴리스 빌드 ProGuard 규칙(축소 전용, 난독화 없음)

# kotlinx.serialization: @Serializable 모델의 serializer를 유지한다
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep,includedescriptorclasses class io.teipub.chargecue.**$$serializer { *; }
-keepclassmembers class io.teipub.chargecue.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class io.teipub.chargecue.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# nucleus 네이티브(JNI) 라이브러리: 네이티브 쪽이 클래스/메서드 이름으로 바인딩·콜백하므로 통째로 유지한다.
# compose-macos-ui(macoscompose)와 decorated-window(window)는 UI 코드라 shrink 대상으로 둔다.
-keep class dev.nucleusframework.notification.** { *; }
-keep class dev.nucleusframework.core.** { *; }
-keep class dev.nucleusframework.darkmodedetector.** { *; }
-keep class dev.nucleusframework.menu.** { *; }
-keep class dev.nucleusframework.sfsymbols.** { *; }
-keep class dev.nucleusframework.energymanager.** { *; }
-keep class dev.nucleusframework.spellcheck.** { *; }
-keep class dev.nucleusframework.hidpi.** { *; }
-keep class dev.nucleusframework.aot.** { *; }
-keep class dev.nucleusframework.graalvm.** { *; }
-keep class dev.nucleusframework.application.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# ServiceLoader로 로드되는 Main 디스패처
-keep class kotlinx.coroutines.swing.SwingDispatcherFactory { *; }
-keep class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler { *; }


# 제외한 decorated-window-tao(build.gradle.kts 참고)와 GraalVM 네이티브 이미지 전용 참조는 JVM 실행에 쓰이지 않는다
-dontwarn dev.nucleusframework.window.**
-dontwarn org.graalvm.**
-dontwarn com.oracle.svm.**
-dontwarn io.github.fletchmckee.liquid.**
-dontwarn kotlinx.datetime.**
