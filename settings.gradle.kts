pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "daily-life-app"

include(":core")

val localProperties = file("local.properties")
val hasSdkDir = localProperties.exists() && localProperties.readText().contains("sdk.dir")
if (System.getenv("ANDROID_HOME") != null || hasSdkDir) {
    include(":app")
}
