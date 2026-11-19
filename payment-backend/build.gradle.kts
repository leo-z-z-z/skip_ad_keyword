import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm") version "1.9.22"
    kotlin("plugin.serialization") version "1.9.22"
    id("io.ktor.plugin") version "2.3.11"
    application
}

group = "com.example.dramaassist"
version = "1.0.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven("https://maven.pkg.jetbrains.space/public/p/ktor/eap")
}

dependencies {
    // Ktor Server
    implementation("io.ktor:ktor-server-core-jvm:2.3.11")
    implementation("io.ktor:ktor-server-netty-jvm:2.3.11")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:2.3.11")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:2.3.11")
    implementation("io.ktor:ktor-server-cors-jvm:2.3.11")
    implementation("io.ktor:ktor-server-auth-jvm:2.3.11")
    implementation("io.ktor:ktor-server-auth-jwt-jvm:2.3.11")
    implementation("io.ktor:ktor-client-cio-jvm:2.3.11")
    implementation("io.ktor:ktor-client-content-negotiation-jvm:2.3.11")
    implementation("io.ktor:ktor-client-serialization-kotlinx-json-jvm:2.3.11")
    implementation("io.ktor:ktor-client-logging-jvm:2.3.11")

    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")

    // Config
    implementation("com.github.s4o2e2a:config4k:1.0.1")

    // Crypto / Security
    implementation("org.bouncycastle:bcprov-jdk18on:1.78")
    implementation("com.auth0:java-jwt:4.5.0")

    // Database (H2 for sandbox, PostgreSQL for prod)
    implementation("io.ktor:ktor-server-h2-jvm:2.3.11")
    implementation("org.jetbrains.exposed:exposed-core:0.49.1")
    implementation("org.jetbrains.exposed:exposed-dao:0.49.1")
    implementation("org.jetbrains.exposed:exposed-jdbc:0.49.1")
    implementation("com.zaxxer:HikariCP:5.1.0")
    runtimeOnly("com.h2database:h2:2.2.224")

    // Logging
    implementation("ch.qos.logback:logback-classic:1.5.6")
    implementation("io.ktor:ktor-server-logging-jvm:2.3.11")

    // Testing
    testImplementation("io.ktor:ktor-server-test-host-jvm:2.3.11")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5:1.9.22")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.1.0")
}

application {
    mainClass.set("com.example.dramaassist.payment.ApplicationKt")
}

tasks.withType<KotlinCompile> {
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-Xjsr305=strict"
    }
}

tasks.test {
    useJUnitPlatform()
}