plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.boot)
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(project(":contracts"))
    implementation(project(":media")) {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-data-jpa")
    }
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springframework.kafka:spring-kafka")
    implementation("com.fasterxml.jackson.core:jackson-databind")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
}

tasks.bootJar { archiveFileName = "worker.jar" }
