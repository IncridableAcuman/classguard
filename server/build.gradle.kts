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

// Part 4 (D-94, C-14 a): the migration program is an own source set of the same build, with its own
// dependencies and its own entry point. Liquibase is on its class path only, never on the server's
// (verifyRuntimeClasspath, K-13). It reuses two classes of the server: the secret file rules (D-113) and
// the expected structure version, so both programs always agree on them.
val migration: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
val migrationImplementation: Configuration by configurations.getting
val migrationRuntimeOnly: Configuration by configurations.getting

// Part 8 (SECURITY_ARCHITECTURE §2.2, D-44, AT-004): the separate insecure-test build is an own source set. It holds
// the only completion of sign-in without the second factor and the rule that requires the test mark; the normal
// program (main) never contains them. Its jar name contains "insecure-test"; it is not part of `assemble`.
val insecureTest: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations.named(insecureTest.implementationConfigurationName) {
    extendsFrom(configurations.implementation.get())
}
configurations.named(insecureTest.runtimeOnlyConfigurationName) {
    extendsFrom(configurations.runtimeOnly.get())
}

// Part 8 (DATABASE_ARCHITECTURE §3): the retention program, an own small program of the same build with its own
// entry point, account and system user; it reuses the storage and audit classes of the server.
val retention: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations.named(retention.implementationConfigurationName) {
    extendsFrom(configurations.implementation.get())
}
configurations.named(retention.runtimeOnlyConfigurationName) {
    extendsFrom(configurations.runtimeOnly.get())
}
// Part 10 (D-143, DATABASE_ARCHITECTURE §3): the part maintenance program, an own small program with its own entry
// point, account and system user; it makes the audit parts of the present month and the next two.
val partition: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations.named(partition.implementationConfigurationName) {
    extendsFrom(configurations.implementation.get())
}
configurations.named(partition.runtimeOnlyConfigurationName) {
    extendsFrom(configurations.runtimeOnly.get())
}
// D-246: the operator setup command, an own small program with its own entry point and database account; the only way
// to make a Platform Operator account (no network route). It reuses the storage, audit and identity classes.
val operatorSetup: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations.named(operatorSetup.implementationConfigurationName) {
    extendsFrom(configurations.implementation.get())
}
configurations.named(operatorSetup.runtimeOnlyConfigurationName) {
    extendsFrom(configurations.runtimeOnly.get())
}
// The insecure-test build has its own retention and operator setup commands (accept only a test database).
insecureTest.compileClasspath += retention.output + operatorSetup.output
insecureTest.runtimeClasspath += retention.output + operatorSetup.output

// The migration command of the insecure-test build (accepts only a test database): an own source set, so that
// Liquibase is never on the class path of the insecure-test server.
val insecureTestMigrate: SourceSet by sourceSets.creating {
    compileClasspath += migration.output + sourceSets.main.get().output
    runtimeClasspath += migration.output + sourceSets.main.get().output
}
configurations.named(insecureTestMigrate.implementationConfigurationName) {
    extendsFrom(migrationImplementation)
}
configurations.named(insecureTestMigrate.runtimeOnlyConfigurationName) {
    extendsFrom(migrationRuntimeOnly)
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

    // Passwords with Argon2id (ADR-012, D-133): Argon2PasswordEncoder of Spring Security (version from the BOM)
    // needs BouncyCastle, which the BOM does not manage (version in libs.versions.toml).
    // Access rules of every route (BACKEND_ARCHITECTURE §1: Spring Security, default "refuse"); version from the BOM.
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.security:spring-security-crypto")
    runtimeOnly(libs.bcprov)

    // Tests: JUnit, AssertJ, Spring test support (versions from the BOM).
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // Module rules (ADR-001, D-104, D-112); not managed by the BOM, version in libs.versions.toml.
    testImplementation(libs.archunit.junit5)
    // Contract test against api/openapi.yaml (ADR-024, D-134); never on a run-time class path of a program.
    testImplementation(libs.openapi.request.validator)
    constraints {
        // Found by the dependency scan (D-138): GHSA-xxph-c9ww-hj94 in guava 32.1.3, brought by the contract test.
        testImplementation(libs.guava) { because("GHSA-xxph-c9ww-hj94") }
    }
    // Temporary PostgreSQL instances for tests only (P3-5 A); never on the run-time class path (K-23).
    testImplementation("org.testcontainers:testcontainers")

    // Migration program of part 4 (D-94): Liquibase and the PostgreSQL driver, versions from the BOM.
    migrationImplementation(platform(SpringBootPlugin.BOM_COORDINATES))
    migrationImplementation("org.liquibase:liquibase-core")
    migrationRuntimeOnly("org.postgresql:postgresql")
    // The tests run the migration program against temporary databases (and NV-6 of AT-193).
    testImplementation(migration.output)
    // The tests start the insecure-test build against test databases (AT-004) and use its completion.
    testImplementation(insecureTest.output)
    // The tests run the retention program against temporary databases.
    testImplementation(retention.output)
    // The tests run the part maintenance program against temporary databases.
    testImplementation(partition.output)
    // The tests run the operator setup command against temporary databases (D-246).
    testImplementation(operatorSetup.output)
    testImplementation(insecureTestMigrate.output)
    testImplementation("org.liquibase:liquibase-core")
}

// Classes of the server that the migration program reuses (only JDK dependencies).
val sharedWithMigration = listOf(
    "uz/classguard/platform/internal/secret/**",
    "uz/classguard/platform/internal/storage/StructureVersion.class",
    "uz/classguard/platform/internal/storage/TestMark.class")

// The migration program as a plain jar with its libraries next to it (lib/), so that it can be installed
// for its own system user without the repository (P3-11).
val migrationJar by tasks.registering(Jar::class) {
    description = "Jar of the migration program (D-94)."
    archiveFileName = "classguard-migrate.jar"
    destinationDirectory = layout.buildDirectory.dir("migration-jar")
    from(migration.output)
    from(sourceSets.main.get().output) { include(sharedWithMigration) }
    val libraries = configurations.named(migration.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.migration.MigrationProgram",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val installMigration by tasks.registering(Sync::class) {
    description = "Puts the migration program and its libraries into build/migration-dist (D-94)."
    into(layout.buildDirectory.dir("migration-dist"))
    from(migrationJar)
    into("lib") { from(configurations.named(migration.runtimeClasspathConfigurationName)) }
}
// The insecure-test build with its libraries next to it (lib/), only on request: never part of a release.
val insecureTestJar by tasks.registering(Jar::class) {
    description = "Jar of the separate insecure-test build (SECURITY_ARCHITECTURE §2.2)."
    archiveFileName = "classguard-insecure-test.jar"
    destinationDirectory = layout.buildDirectory.dir("insecure-test-jar")
    from(insecureTest.output) { exclude("uz/classguard/retention/**", "uz/classguard/operatorsetup/**") }
    from(sourceSets.main.get().output)
    val libraries = configurations.named(insecureTest.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.insecure.InsecureTestApplication",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val insecureTestRetentionJar by tasks.registering(Jar::class) {
    description = "Retention command of the insecure-test build (accepts only a test database)."
    archiveFileName = "classguard-insecure-test-retention.jar"
    destinationDirectory = layout.buildDirectory.dir("insecure-test-jar")
    from(insecureTest.output) { include("uz/classguard/retention/**") }
    from(retention.output)
    from(sourceSets.main.get().output)
    val libraries = configurations.named(retention.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.retention.InsecureTestRetention",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val insecureTestMigrateJar by tasks.registering(Jar::class) {
    description = "Migration command of the insecure-test build (accepts only a test database)."
    archiveFileName = "classguard-insecure-test-migrate.jar"
    destinationDirectory = layout.buildDirectory.dir("insecure-test-jar")
    from(insecureTestMigrate.output)
    from(migration.output)
    from(sourceSets.main.get().output) { include(sharedWithMigration) }
    val libraries = configurations.named(insecureTestMigrate.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.migration.InsecureTestMigration",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val insecureTestOperatorSetupJar by tasks.registering(Jar::class) {
    description = "Operator setup command of the insecure-test build (accepts only a test database)."
    archiveFileName = "classguard-insecure-test-operator-setup.jar"
    destinationDirectory = layout.buildDirectory.dir("insecure-test-jar")
    from(insecureTest.output) { include("uz/classguard/operatorsetup/**") }
    from(operatorSetup.output)
    from(sourceSets.main.get().output)
    val libraries = configurations.named(operatorSetup.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.operatorsetup.InsecureTestOperatorSetup",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val installInsecureTest by tasks.registering(Sync::class) {
    description = "Puts the insecure-test build, its commands and their libraries into build/insecure-test-dist."
    into(layout.buildDirectory.dir("insecure-test-dist"))
    from(insecureTestJar, insecureTestRetentionJar, insecureTestMigrateJar, insecureTestOperatorSetupJar)
    into("lib") {
        from(configurations.named(insecureTest.runtimeClasspathConfigurationName))
        from(configurations.named(insecureTestMigrate.runtimeClasspathConfigurationName))
    }
}

// The retention program with its libraries next to it (lib/), for its own system user.
val retentionJar by tasks.registering(Jar::class) {
    description = "Jar of the retention program (DATABASE_ARCHITECTURE §3)."
    archiveFileName = "classguard-retention.jar"
    destinationDirectory = layout.buildDirectory.dir("retention-jar")
    from(retention.output)
    from(sourceSets.main.get().output)
    val libraries = configurations.named(retention.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.retention.RetentionProgram",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val installRetention by tasks.registering(Sync::class) {
    description = "Puts the retention program and its libraries into build/retention-dist."
    into(layout.buildDirectory.dir("retention-dist"))
    from(retentionJar)
    into("lib") { from(configurations.named(retention.runtimeClasspathConfigurationName)) }
}

// The part maintenance program with its libraries next to it (lib/), for its own system user (D-143).
val partitionJar by tasks.registering(Jar::class) {
    description = "Jar of the part maintenance program (DATABASE_ARCHITECTURE §3, D-143)."
    archiveFileName = "classguard-partition.jar"
    destinationDirectory = layout.buildDirectory.dir("partition-jar")
    from(partition.output)
    from(sourceSets.main.get().output)
    val libraries = configurations.named(partition.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.partition.PartitionProgram",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val installPartition by tasks.registering(Sync::class) {
    description = "Puts the part maintenance program and its libraries into build/partition-dist."
    into(layout.buildDirectory.dir("partition-dist"))
    from(partitionJar)
    into("lib") { from(configurations.named(partition.runtimeClasspathConfigurationName)) }
}

// The operator setup command with its libraries next to it (lib/), run by the server administrator (D-246).
val operatorSetupJar by tasks.registering(Jar::class) {
    description = "Jar of the operator setup command (D-246)."
    archiveFileName = "classguard-operator-setup.jar"
    destinationDirectory = layout.buildDirectory.dir("operator-setup-jar")
    from(operatorSetup.output)
    from(sourceSets.main.get().output)
    val libraries = configurations.named(operatorSetup.runtimeClasspathConfigurationName)
    manifest {
        attributes(
            "Main-Class" to "uz.classguard.operatorsetup.OperatorSetupProgram",
            "Class-Path" to libraries.map { configuration ->
                configuration.incoming.artifacts.artifactFiles.files.joinToString(" ") { "lib/" + it.name }
            })
    }
}
val installOperatorSetup by tasks.registering(Sync::class) {
    description = "Puts the operator setup command and its libraries into build/operator-setup-dist."
    into(layout.buildDirectory.dir("operator-setup-dist"))
    from(operatorSetupJar)
    into("lib") { from(configurations.named(operatorSetup.runtimeClasspathConfigurationName)) }
}

tasks.assemble {
    dependsOn(installMigration, installRetention, installPartition, installOperatorSetup)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Werror", "-parameters"))
}

// Part 9 (D-138): every resolved version is written to gradle.lockfile; a change of a version needs a new lock
// (./gradlew dependencies --write-locks for every configuration via resolveAndLockAll). The dependency scan reads it.
dependencyLocking {
    lockAllConfigurations()
}
tasks.register("resolveAndLockAll") {
    description = "Resolves every configuration and writes gradle.lockfile (run with --write-locks)."
    notCompatibleWithConfigurationCache("resolves configurations at execution time")
    doFirst {
        require(gradle.startParameter.isWriteDependencyLocks) { "run with --write-locks" }
    }
    doLast {
        configurations.filter { it.isCanBeResolved }.forEach { it.resolve() }
    }
}

// Map 19.2 (D-227): the API description is shipped in the program and shown to signed-in users.
tasks.processResources {
    from(rootProject.layout.projectDirectory.file("../api/openapi.yaml")) { into("api") }
}

tasks.test {
    useJUnitPlatform()
    // One test process; no parallel tests (readiness plan §5).
    maxParallelForks = 1
    // The whole suite runs in this one process, and the architecture tests keep the imported classes of the server
    // for the whole run; above Gradle's default of 512 MB the suite ran out of heap (OutOfMemoryError in
    // SignInConcurrencyTest) once the server grew past it on 2026-12-27 (map 21.14).
    maxHeapSize = "1536m"
    systemProperty("junit.jupiter.execution.parallel.enabled", "false")
    // No helper container with the Docker socket (R-12); the tests remove their own containers.
    environment("TESTCONTAINERS_RYUK_DISABLED", "true")
    // The contract test reads the API description (ADR-024, D-134).
    inputs.file(rootProject.layout.projectDirectory.file("../api/openapi.yaml"))
    // The packaged migration program is run as its own process by MigrationProgramProcessTest.
    dependsOn(installMigration)
    val distribution = layout.buildDirectory.dir("migration-dist")
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Dclassguard.test.migration-dist=" + distribution.get().asFile.absolutePath)
    })
    // Without Docker: -Pclassguard.test.native-postgres=/usr/lib/postgresql/18/bin makes every test database a
    // throwaway native PostgreSQL cluster (support/NativeCluster); tests that need the container are skipped.
    val nativePostgres = providers.gradleProperty("classguard.test.native-postgres").orElse("")
    inputs.property("nativePostgres", nativePostgres)
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Dclassguard.test.native-postgres=" + nativePostgres.get())
    })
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
