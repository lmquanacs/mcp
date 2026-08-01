plugins {
    java
    application
}

group = "dev.mcp"
version = "0.1.0"

java {
    // Targets the Java 17 API and bytecode level regardless of the JDK running Gradle.
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

val jacksonVersion = "2.18.2"
val jettyVersion = "12.1.11"
val servletApiVersion = "6.1.0"
val slf4jVersion = "2.0.18"
val junitVersion = "5.14.4"

dependencies {
    // The MCP Java SDK only negotiates up to protocol version 2025-11-25 (see README), so
    // this server talks the 2026-07-28 wire format directly: plain Jackson for JSON-RPC,
    // Jetty as a servlet container, nothing SDK-specific.
    implementation(platform("com.fasterxml.jackson:jackson-bom:$jacksonVersion"))
    implementation("com.fasterxml.jackson.core:jackson-databind")

    implementation("org.eclipse.jetty.ee11:jetty-ee11-servlet:$jettyVersion")
    implementation("jakarta.servlet:jakarta.servlet-api:$servletApiVersion")

    implementation("org.slf4j:slf4j-api:$slf4jVersion")
    runtimeOnly("org.slf4j:slf4j-simple:$slf4jVersion")

    testImplementation(platform("org.junit:junit-bom:$junitVersion"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "dev.mcp.workspace.Main"
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 17
    options.compilerArgs.addAll(listOf("-Xlint:all,-serial,-processing"))
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
}
