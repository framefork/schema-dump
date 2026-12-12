pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.framefork.build") version "0.7.2"
}

framefork {
    minJavaVersion = 21
    jdkVersion = 25
    jspecifyMode = true
    dependencyLocking = true
}

rootProject.name = "schema-dump"
