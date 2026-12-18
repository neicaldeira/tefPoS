plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    api(project(":core:api"))
    api(project(":acquirer:api"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
}

dependencies {
    testImplementation(project(":acquirer:simulator"))
    testImplementation(libs.okhttp.mockwebserver)
}
