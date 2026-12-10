plugins {
    java
    jacoco
    id("org.springframework.boot") version "4.1.2"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.evfleet"
version = "0.0.1-SNAPSHOT"
description = "system-zarzadzania-flota-ev"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("com.fasterxml.jackson.core:jackson-databind")
    // Podstawowe moduły Spring Boot
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    // Baza danych i obsługa PostGIS
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.hibernate.orm:hibernate-spatial")
    // Spring Security
    implementation("org.springframework.boot:spring-boot-starter-security")

    // Obsługa JWT (JSON Web Tokens)
    implementation("io.jsonwebtoken:jjwt-api:0.12.5")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.5")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.5")
    // Lombok
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")
    // Testy
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    // W Spring Boot 4 starter testów warstwy web nazywa się webmvc-test (dawny web-test nie istnieje)
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

}

tasks.withType<Test> {
    useJUnitPlatform()
}

// Raport pokrycia kodu testami (build/reports/jacoco/test): HTML do przeglądania, CSV do arkusza wyników testów
tasks.test {
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        html.required = true
        csv.required = true
        xml.required = false
    }
}
