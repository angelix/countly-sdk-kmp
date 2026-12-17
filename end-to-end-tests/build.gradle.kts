// Tests of the SDK against a real Countly server: what the server logged of each request, and what it counted.
// ./gradlew :end-to-end-tests:jvmTest starts the sample's Countly server in Docker, under a name, a port and data of its
// own, runs the tests and removes the server and its data again. The tests use the SDK's public API only, as an app does,
// and are common code, so that another platform needs no more than its target and its Platform file.
// The module is never published, and no other module's check runs it: it needs Docker.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    jvmToolchain(libs.versions.jvm.toolchain.get().toInt())

    jvm()

    sourceSets {
        commonTest.dependencies {
            implementation(project(":sdk"))
            implementation(kotlin("test"))
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies {
            implementation(libs.ktor.client.okhttp)
            runtimeOnly(libs.slf4j.nop)
        }
    }
}

val serverPort = "8090"

/** The docker compose command for the tests' own server, with [arguments]. */
fun Exec.compose(vararg arguments: String) {
    environment("SAMPLE_SERVER_PORT", serverPort)
    commandLine(
        listOf("docker", "compose", "-p", "countly-kmp-end-to-end", "-f", rootProject.file("sample/server/docker-compose.yml").path) +
            arguments,
    )
}

val removeCountlyServer = tasks.register<Exec>("removeCountlyServer") {
    description = "Removes the Countly server of the end-to-end tests, with its data."
    compose("down", "--volumes")
    mustRunAfter("jvmTest")
}

val startCountlyServer = tasks.register<Exec>("startCountlyServer") {
    description = "Starts the Countly server of the end-to-end tests, and waits until it answers."
    compose("up", "--detach", "--wait", "--wait-timeout", "300")
    finalizedBy(removeCountlyServer)
}

tasks.named<Test>("jvmTest") {
    description = "Runs the end-to-end tests on the JVM, against a Countly server in Docker."
    dependsOn(startCountlyServer)
    systemProperty("countly.serverUrl", "http://localhost:$serverPort")
    //the server is part of what is tested, and it is not among the task's inputs
    outputs.upToDateWhen { false }
}
