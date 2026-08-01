plugins {
    kotlin("jvm") version "1.5.31"
    application
}

group = "dev.mcp"
version = "0.1.0"

// Kotlin 1.5.x does not support emitting Java 17 bytecode (added in 1.6.20), so this
// project targets Java 11 instead of the Java 17 used by the sibling mcp-client module.
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions {
        jvmTarget = "11"
    }
}

// Jackson/SLF4j/JUnit versions contemporaneous with Kotlin 1.5 (released 2021), kept in
// step with mcp-client where the newer major versions there don't apply here.
val jacksonVersion = "2.13.5"
val slf4jVersion = "1.7.36"
val junitVersion = "5.8.2"

dependencies {
    implementation(kotlin("stdlib-jdk8"))
    implementation(kotlin("reflect"))

    // Transport is java.net.http.HttpClient (JDK-native); Jackson only for JSON-RPC bodies.
    implementation(platform("com.fasterxml.jackson:jackson-bom:$jacksonVersion"))
    implementation("com.fasterxml.jackson.core:jackson-databind")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:$jacksonVersion")

    implementation("org.slf4j:slf4j-api:$slf4jVersion")
    runtimeOnly("org.slf4j:slf4j-simple:$slf4jVersion")

    testImplementation(platform("org.junit:junit-bom:$junitVersion"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("dev.mcp.client.DemoKt")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
}
