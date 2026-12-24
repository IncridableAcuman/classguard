import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    java
    alias(libs.plugins.spring.boot)
}

group = "uz.classguard"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Spring Boot BOM: versions of all Spring-managed libraries (no own versions).
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    testImplementation(platform(SpringBootPlugin.BOM_COORDINATES))

    // HTTPS server (embedded Tomcat) for part 1: start, stop, TLS only (D-86, D-90, D-91).
    implementation("org.springframework.boot:spring-boot-starter-webmvc")

    // Database access of part 3: JdbcClient, transactions, HikariCP pool (ADR-006, D-85; P3-4).
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    // PostgreSQL driver, needed only at run time; the code uses java.sql and javax.sql (P3-4).
    runtimeOnly("org.postgresql:postgresql")

    // Tests: JUnit, AssertJ, Spring test support (versions from the BOM).
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // Module rules (ADR-001, D-104, D-112); not managed by the BOM, version in libs.versions.toml.
    testImplementation(libs.archunit.junit5)
    // Temporary PostgreSQL instances for tests only (P3-5 A); never on the run-time class path (K-23).
    testImplementation("org.testcontainers:testcontainers")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Werror", "-parameters"))
}

tasks.test {
    useJUnitPlatform()
    // One test process; no parallel tests (readiness plan §5).
    maxParallelForks = 1
    systemProperty("junit.jupiter.execution.parallel.enabled", "false")
    // No helper container with the Docker socket (R-12); the tests remove their own containers.
    environment("TESTCONTAINERS_RYUK_DISABLED", "true")
}

// K-13, K-23: no migration tool, no test container library and no Docker client in the server program.
val verifyRuntimeClasspath by tasks.registering {
    description = "Fails if a forbidden library is on the run-time class path of the server."
    val components = configurations.runtimeClasspath.map { configuration ->
        configuration.incoming.resolutionResult.allComponents.map { it.moduleVersion.toString() }.sorted()
    }
    inputs.property("components", components)
    doLast {
        val forbidden = listOf("org.liquibase:", "org.flywaydb:", "org.testcontainers:", "com.github.docker-java:")
        val found = components.get().filter { component -> forbidden.any { component.startsWith(it) } }
        if (found.isNotEmpty()) {
            throw GradleException("Forbidden on the run-time class path: $found")
        }
    }
}
tasks.check {
    dependsOn(verifyRuntimeClasspath)
}
