plugins {
    `java-library`
    `maven-publish`
    signing
    jacoco
    alias(libs.plugins.sonarqube)
    alias(libs.plugins.pitest)
}

group = "com.ldiamond"
version = "5.0.0"
description = "OpenRewrite recipes that fix the silent bugs detected by com.ldiamond:architectureunittests"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
    withSourcesJar()
    withJavadocJar()
}

dependencies {
    implementation(platform(libs.rewrite.recipe.bom))
    implementation(libs.rewrite.java)
    runtimeOnly(libs.rewrite.java17)
    runtimeOnly(libs.rewrite.java21)
    runtimeOnly(libs.rewrite.java25)

    // Recipes are annotated with JSpecify nullness annotations
    compileOnly(libs.jspecify)

    testImplementation(libs.rewrite.test)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)

    // Checks this project's own classes against the ArchitectureUnitTests rules its recipes fix in other projects
    testImplementation(libs.architectureunittests)

    // Types referenced by the code under test in the recipe tests: put on the parser classpath, never on the recipe's runtime classpath
    testRuntimeOnly(libs.spring.context)
    testRuntimeOnly(libs.spring.tx)
    testRuntimeOnly(libs.spring.web)
    testRuntimeOnly(libs.jspecify)
    testRuntimeOnly(libs.jakarta.annotation.api)
    testRuntimeOnly(libs.jsr305)
    testRuntimeOnly(libs.jakarta.persistence.api)
    testRuntimeOnly(libs.jakarta.validation.api)
    testRuntimeOnly(libs.slf4j.api)
    testRuntimeOnly(libs.log4j.api)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all", "-Xlint:-processing", "-Xlint:-serial"))
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport) // SonarCloud reads coverage from the XML report
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
    }
}

// Mutation testing checks that the tests catch changes to the code, not only that they run it.
// Runs as part of `check`, and so `build`; on its own: ./gradlew pitest  (report in build/reports/pitest)
pitest {
    pitestVersion = libs.versions.pitest.core
    junit5PluginVersion = libs.versions.pitest.junit5
    targetClasses = setOf("com.ldiamond.fixsilentbugs.*")
    targetTests = setOf("com.ldiamond.fixsilentbugs.*")
    // Reads the compiled class files rather than running the recipes, so it can't see PIT's in-memory mutants
    excludedTestClasses = setOf("com.ldiamond.fixsilentbugs.ArchitectureUnitTests")
    threads = Runtime.getRuntime().availableProcessors()
    outputFormats = setOf("HTML", "XML")
    timestampedReports = false
    exportLineCoverage = true
    // Fail below these floors (percent), a few points under the current figures:
    // mutation score 88%, line coverage 95%, test strength 92%. Raise them as the tests improve.
    mutationThreshold = 77
    coverageThreshold = 88
    testStrengthThreshold = 83
}

tasks.check {
    dependsOn(tasks.pitest)
}

sonar {
    properties {
        property("sonar.projectKey", "larrydiamond_FixSilentBugsJava")
        property("sonar.organization", "larrydiamond-github")
        property("sonar.projectName", "FixSilentBugsJava")
        property("sonar.sourceEncoding", "UTF-8")
        property("sonar.scm.disabled", "true")
        // Every test asserts through OpenRewrite's RewriteTest.rewriteRun, which fails the test when the recipe output
        // differs from the expected source. Sonar does not know that method, so it reports each test as having no assertion.
        property("sonar.issue.ignore.multicriteria", "rewriteRunAsserts")
        property("sonar.issue.ignore.multicriteria.rewriteRunAsserts.ruleKey", "java:S2699")
        property("sonar.issue.ignore.multicriteria.rewriteRunAsserts.resourceKey", "src/test/java/**/*")
    }
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            pom {
                name = "Fix Silent Bugs Java"
                description = project.description
                url = "https://github.com/larrydiamond/FixSilentBugsJava"
                inceptionYear = "2026"
                licenses {
                    license {
                        name = "The Apache License, Version 2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                    }
                }
                developers {
                    developer {
                        id = "ldiamond"
                        name = "Larry Diamond"
                        email = "ldiamond@ldiamond.com"
                    }
                }
                scm {
                    connection = "scm:git:git://github.com/larrydiamond/FixSilentBugsJava.git"
                    developerConnection = "scm:git:ssh://github.com:larrydiamond/FixSilentBugsJava.git"
                    url = "https://github.com/larrydiamond/FixSilentBugsJava"
                }
            }
        }
    }
    repositories {
        // A Maven repository layout on disk, zipped by centralBundle for upload to the Central Portal
        maven {
            name = "centralStaging"
            url = uri(layout.buildDirectory.dir("central-staging"))
        }
    }
}

// Central requires every file to be signed. Signs with the local gpg command and its default key;
// set signing.gnupg.keyName in ~/.gradle/gradle.properties to pick another key.
signing {
    useGpgCmd()
    sign(publishing.publications["mavenJava"])
}

val cleanCentralStaging by tasks.registering(Delete::class) {
    delete(layout.buildDirectory.dir("central-staging"))
}

tasks.named("publishMavenJavaPublicationToCentralStagingRepository") {
    dependsOn(cleanCentralStaging)
}

// The bundle to upload at https://central.sonatype.com/publishing/deployments ("Publish Component"):
//   ./gradlew centralBundle   ->   build/distributions/fixsilentbugsjava-<version>-bundle.zip
val centralBundle by tasks.registering(Zip::class) {
    group = "publishing"
    description = "Builds the signed Maven Central Portal upload bundle"
    dependsOn("publishMavenJavaPublicationToCentralStagingRepository")
    from(layout.buildDirectory.dir("central-staging"))
    exclude("**/maven-metadata*")
    archiveFileName = "${project.name}-${project.version}-bundle.zip"
    destinationDirectory = layout.buildDirectory.dir("distributions")
}
