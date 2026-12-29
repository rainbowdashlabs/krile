import com.github.jengelman.gradle.plugins.shadow.transformers.Log4j2PluginsCacheFileTransformer
import com.github.spotbugs.snom.Confidence
import com.github.spotbugs.snom.Effort
import com.github.spotbugs.snom.SpotBugsTask

plugins {
    java
    alias(libs.plugins.spotless)
    alias(libs.plugins.shadow)
    alias(libs.plugins.spotbugs)
}

repositories {
    mavenCentral()
    maven("https://eldonexus.de/repository/maven-public/")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

spotless {
    java {
        target("src/**/*.java")
        licenseHeaderFile(rootProject.file("HEADER.txt"))
        trimTrailingWhitespace()
        endWithNewline()
        palantirJavaFormat(libs.versions.palantir.get()).formatJavadoc(false)
        removeUnusedImports()
        importOrder("", "java", "javax", "\\#")
        encoding("UTF-8")
    }

    format("locales") {
        target("src/main/resources/locale/**/*.ftl")
        encoding("UTF-8")
    }
}

spotbugs {
    ignoreFailures = false
    effort = Effort.MAX
    reportLevel = Confidence.LOW
    includeFilter = rootProject.layout.projectDirectory.file("spotbugs/null.xml")
}

val mockitoAgent: Configuration = configurations.create("mockitoAgent")

configurations.all {
    exclude(group = "org.slf4j", module = "slf4j-simple")
    exclude(group = "club.minnced", module = "opus-java")
}

dependencies {
    implementation(libs.jgit)
    implementation(libs.aether.common)
    implementation(libs.aether.discord.oauth)
    implementation(libs.javalin)
    compileOnly(libs.javalin.openapi.specification)
    implementation(libs.jda)
    implementation(libs.jda.commands)

    implementation(libs.ocular)
    annotationProcessor(libs.ocular)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.yaml)
    compileOnly(libs.jetbrains.annotations)
    compileOnly(libs.jspecify)

    implementation(libs.postgresql)
    implementation(libs.bundles.sadu)

    implementation(libs.bundles.log4j)
    implementation(libs.log.util) {
        exclude("org.apache.logging.log4j")
    }

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit)
    testImplementation(libs.mockito)
    mockitoAgent(libs.mockito) { isTransitive = false }
    testCompileOnly(libs.jetbrains.annotations)
    testImplementation(libs.aether.api.spec)
    testCompileOnly(libs.jspecify)
}

tasks {
    register<JavaExec>("generateApiSpec") {
        group = "build"
        description = "Writes the OpenAPI description of the web API."
        dependsOn("compileTestJava")
        mainClass = "de.chojo.krile.api.ApiDescriptionWriter"
        classpath = sourceSets.test.get().runtimeClasspath
    }

    register<JavaExec>("run") {
        group = "application"
        description = "Runs the bot from the build, with the working directory as its base."
        mainClass = "de.chojo.krile.Krile"
        classpath = sourceSets.main.get().runtimeClasspath
        workingDir = projectDir
    }

    processResources {
        val version = project.version.toString()
        inputs.property("version", version)
        filesMatching("version") {
            expand("version" to version)
        }
    }

    compileJava {
        options.encoding = "UTF-8"
        options.compilerArgs.add("-parameters")
    }

    javadoc {
        options.encoding = "UTF-8"
    }

    test {
        useJUnitPlatform()
        jvmArgs("-javaagent:${mockitoAgent.asPath}")
        environment.remove("KRILE_TOKEN")
        environment.remove("KRILE_OAUTH_SECRET")
        environment.remove("KRILE_URL")
        environment.remove("KRILE_REDIRECT_URI")
        testLogging {
            events("passed", "skipped", "failed")
        }
    }

    shadowJar {
        filesMatching(listOf("META-INF/services/**", "**/Log4j2Plugins.dat")) {
            duplicatesStrategy = DuplicatesStrategy.INCLUDE
        }
        transform(Log4j2PluginsCacheFileTransformer::class.java)
        mergeServiceFiles()
        manifest {
            attributes(mapOf("Main-Class" to "de.chojo.krile.Krile"))
        }
    }

    build {
        dependsOn(shadowJar)
    }

    named<SpotBugsTask>("spotbugsMain") {
        reports.create("html") { required = true }
        reports.create("xml") { required = true }
    }

    named("spotbugsTest") { enabled = false }
}
