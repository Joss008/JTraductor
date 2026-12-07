import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "org.example.project.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "JTraductor"
            packageVersion = "1.0.0"
            vendor = "JTraductor"
            description = "Intérprete de Voz IA en Tiempo Real (Android & Desktop)"
            // Módulos JRE necesarios para audio (java.desktop) y certificados TLS/HTTPS a Gemini (jdk.crypto.ec)
            modules("java.desktop", "java.naming", "jdk.crypto.ec", "jdk.unsupported")
        }
    }
}
