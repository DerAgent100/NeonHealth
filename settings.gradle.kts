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

rootProject.name = "NeonHealth"
include(":shared", ":androidApp", ":desktopApp", ":huawei", ":bandDesktop")
