plugins {
    id("org.framefork.build.library-published")
}

dependencies {
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

project.description = "Dump a live MySQL or PostgreSQL schema into a deterministic SQL file, through JDBC only"

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "org.framefork.schema.dump")
    }
}
