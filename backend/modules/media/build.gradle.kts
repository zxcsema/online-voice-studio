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
    implementation("org.springframework:spring-webmvc")
    compileOnly("jakarta.servlet:jakarta.servlet-api")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("io.minio:minio:8.5.17")
    implementation("com.fasterxml.jackson.core:jackson-databind")
}
