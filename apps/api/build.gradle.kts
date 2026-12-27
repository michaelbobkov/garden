import com.github.spotbugs.snom.Confidence
import com.github.spotbugs.snom.Effort
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
    alias(libs.plugins.spotbugs)
}

group = "dev.gardenui"
version = "0.1.0"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

// Supply chain (OWASP A03): every resolved configuration is locked; refresh with --write-locks.
dependencyLocking { lockAllConfigurations() }

repositories { mavenCentral() }

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation(libs.caffeine)

    testImplementation(platform(SpringBootPlugin.BOM_COORDINATES))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation(libs.archunit.junit5)
    testImplementation(libs.swagger.request.validator.mockmvc)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    constraints {
        // swagger-core 1.6.x (via swagger-request-validator, test only) pulls guava 32.1.3:
        // GHSA-xxph-c9ww-hj94 (High). Force the fixed line until upstream bumps it.
        testImplementation("com.google.guava:guava:33.8.0-jre") {
            because("GHSA-xxph-c9ww-hj94 fixed in 33.7.2")
        }
    }

    spotbugsPlugins(libs.findsecbugs)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial", "-Werror", "-parameters"))
}

tasks.test {
    useJUnitPlatform()
    // Used by ProcessRunnerIT to prove the Garden subprocess does NOT inherit the parent environment.
    environment("GARDEN_UI_TEST_PARENT_SECRET", "must-not-leak")
    jvmArgs("-XX:+EnableDynamicAgentLoading")
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

spotless {
    java {
        target("src/**/*.java")
        googleJavaFormat()
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}

spotbugs {
    effort = Effort.MAX
    reportLevel = Confidence.MEDIUM
    excludeFilter = file("config/spotbugs/exclude.xml")
}

tasks.named<com.github.spotbugs.snom.SpotBugsTask>("spotbugsMain") {
    reports.create("html") { required = true }
    reports.create("sarif") { required = true }
}
tasks.named<com.github.spotbugs.snom.SpotBugsTask>("spotbugsTest") { enabled = false }

tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    archiveFileName = "app.jar"
}
tasks.named<Jar>("jar") { enabled = false }
