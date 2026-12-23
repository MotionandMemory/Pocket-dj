pluginManagement { repositories { gradlePluginPortal(); mavenCentral(); google() } }
dependencyResolutionManagement { repositories { mavenCentral(); google() } }
rootProject.name = "outfit-planner"
include(":core")
// The app needs the Android SDK; the rules in :core can be built and tested without it.
if (System.getenv("ANDROID_HOME") != null || file("local.properties").exists()) include(":app")
