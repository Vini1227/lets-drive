rootProject.name = "LetsDrive"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
                includeGroupAndSubgroups("org.chromium")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

val mapboxDownloadsToken: String = run {
    val props = java.util.Properties()
    val f = file("local.properties")
    if (f.exists()) f.inputStream().use { props.load(it) }
    props.getProperty("MAPBOX_DOWNLOADS_TOKEN")?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("MAPBOX_DOWNLOADS_TOKEN").orEmpty()
}

dependencyResolutionManagement {
    repositories {
        if (mapboxDownloadsToken.isNotBlank()) {
            maven {
                url = uri("https://api.mapbox.com/downloads/v2/releases/maven")
                credentials {
                    username = "mapbox"
                    password = mapboxDownloadsToken
                }
                authentication {
                    create<org.gradle.authentication.http.BasicAuthentication>("basic")
                }
            }
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
                includeGroupAndSubgroups("org.chromium")
            }
        }
        mavenCentral()
    }
}

include(":composeApp")
