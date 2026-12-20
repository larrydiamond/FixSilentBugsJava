plugins {
    `java-library`
    `maven-publish`
    jacoco
    id("org.sonarqube") version "7.6.0.18749"
}

group = "com.ldiamond"
version = "0.1.0-SNAPSHOT"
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
    implementation(platform("org.openrewrite.recipe:rewrite-recipe-bom:3.37.0"))
    implementation("org.openrewrite:rewrite-java")
    runtimeOnly("org.openrewrite:rewrite-java-17")
    runtimeOnly("org.openrewrite:rewrite-java-21")
    runtimeOnly("org.openrewrite:rewrite-java-25")

    // Recipes are annotated with JSpecify nullness annotations
    compileOnly("org.jspecify:jspecify:1.0.0")

    testImplementation("org.openrewrite:rewrite-test")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // Types referenced by the code under test in the recipe tests: put on the parser classpath, never on the recipe's runtime classpath
    testRuntimeOnly("org.springframework:spring-context:7.1.1")
    testRuntimeOnly("org.springframework:spring-tx:7.1.1")
    testRuntimeOnly("org.springframework:spring-web:7.1.1")
    testRuntimeOnly("org.jspecify:jspecify:1.0.0")
    testRuntimeOnly("jakarta.annotation:jakarta.annotation-api:3.0.0")
    testRuntimeOnly("com.google.code.findbugs:jsr305:3.0.2")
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

sonar {
    properties {
        property("sonar.projectKey", "larrydiamond_FixSilentBugsJava")
        property("sonar.organization", "larrydiamond-github")
        property("sonar.projectName", "FixSilentBugsJava")
        property("sonar.sourceEncoding", "UTF-8")
        property("sonar.scm.disabled", "true")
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
                licenses {
                    license {
                        name = "The Apache License, Version 2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                    }
                }
            }
        }
    }
}
