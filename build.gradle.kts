plugins {
    `java-library`
    `maven-publish`
    signing
}

repositories {
    mavenCentral()
}

java {
    withSourcesJar()
    withJavadocJar()
}

sourceSets {
    main { java.srcDir("src/generated/java") }
    // The examples compile with the tests, so CI keeps them working.
    test { java.srcDir("examples") }
}

dependencies {
    api("com.fasterxml.jackson.core:jackson-databind:2.23.0")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
    // The lint gate: any compiler warning fails the build.
    options.compilerArgs.addAll(listOf("-Xlint:all,-serial,-processing", "-Werror"))
}

tasks.javadoc {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        addStringOption("Xdoclint:none", "-quiet")
    }
}

tasks.test {
    useJUnitPlatform()
    systemProperty("sdk.version", project.version.toString())
}

tasks.jar {
    manifest {
        attributes(
            "Implementation-Title" to "Click Ambassador Java SDK",
            "Implementation-Version" to project.version,
            "Implementation-Vendor" to "Click Ambassador",
            "Automatic-Module-Name" to "com.clickambassador",
        )
    }
}

// ./gradlew example -Pname=PublicMarketplace
tasks.register<JavaExec>("example") {
    group = "application"
    description = "Runs one of the examples: -Pname=PublicMarketplace | Business | Creator"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = (findProperty("name") ?: "PublicMarketplace").toString()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            pom {
                name = "Click Ambassador Java SDK"
                description = "The official Java SDK for the Click Ambassador API."
                url = "https://clickambassador.com/developers"
                licenses {
                    license {
                        name = "MIT License"
                        url = "https://opensource.org/licenses/MIT"
                    }
                }
                developers {
                    developer {
                        name = "Click Ambassador"
                        email = "support@clickambassador.com"
                        organization = "Click Ambassador"
                        organizationUrl = "https://clickambassador.com"
                    }
                }
                scm {
                    url = "https://github.com/clickambassador/clickambassador-java"
                    connection = "scm:git:https://github.com/clickambassador/clickambassador-java.git"
                    developerConnection = "scm:git:https://github.com/clickambassador/clickambassador-java.git"
                }
            }
        }
    }
    repositories {
        // A local directory in Maven layout; release.yml zips it for the Central Portal.
        maven {
            name = "CentralStaging"
            url = uri(layout.buildDirectory.dir("central-staging"))
        }
        // Used by release.yml with the workflow's own GITHUB_TOKEN.
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/clickambassador/clickambassador-java")
            credentials {
                username = System.getenv("GITHUB_ACTOR")
                password = System.getenv("GITHUB_TOKEN")
            }
        }
    }
}

// Signs only when release.yml is given a key (Maven Central wants signatures; nothing else does).
signing {
    val key = System.getenv("MAVEN_GPG_PRIVATE_KEY")
    if (!key.isNullOrBlank()) {
        useInMemoryPgpKeys(key, System.getenv("MAVEN_GPG_PASSPHRASE") ?: "")
        sign(publishing.publications["maven"])
    }
}
