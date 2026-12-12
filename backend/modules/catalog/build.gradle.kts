plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.kotlin.jpa)
    alias(libs.plugins.kotlin.allopen)
}

kotlin { jvmToolchain(21) }

allOpen { annotation("jakarta.persistence.Entity") }

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(project(":contracts"))
    implementation(project(":studio"))
    implementation(project(":production"))
    implementation(project(":media"))
    implementation(project(":identity"))
    implementation("org.springframework:spring-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("jakarta.validation:jakarta.validation-api")
    implementation("org.springframework.security:spring-security-oauth2-jose")
    implementation("org.springframework.security:spring-security-core")
    implementation("com.fasterxml.jackson.core:jackson-databind")
}
