plugins {
    id("org.framefork.build.library-internal")
}

dependencies {
    testImplementation(project(":schema-dump"))
    testImplementation(libs.testcontainers.mysql)
    testRuntimeOnly(libs.mysql.connector.j)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    // The golden files, which -Dgolden.update=true rewrites from the dumps. The test reads them from the source directory, which is on its classpath too,
    // so a change to one reruns it; the path itself is no input.
    val goldenDirectory = layout.projectDirectory.dir("src/test/resources/golden").asFile.absolutePath
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dgolden.dir=$goldenDirectory") })
    systemProperty("golden.update", providers.systemProperty("golden.update").getOrElse("false"))
}
