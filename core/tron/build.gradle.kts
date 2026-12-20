plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.android.built.in1.kotlin)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

val backupGrpc = providers.gradleProperty("tronBackupGrpc").orElse("").get()
val backupSolidityGrpc = providers.gradleProperty("tronBackupSolidityGrpc").orElse("").get()
val grpcEndpoint = Regex("[A-Za-z0-9.-]+:[0-9]{1,5}")
require(
    (backupGrpc.isEmpty() && backupSolidityGrpc.isEmpty()) ||
        (grpcEndpoint.matches(backupGrpc) && grpcEndpoint.matches(backupSolidityGrpc))
) { "Configure both TRON backup gRPC endpoints as host:port" }

android {
    namespace = "com.profpay.core.tron"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        minSdk = 29

        buildConfigField("String", "TRON_BACKUP_GRPC", "\"$backupGrpc\"")
        buildConfigField("String", "TRON_BACKUP_SOLIDITY_GRPC", "\"$backupSolidityGrpc\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // Kotlin
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // Network
    implementation(libs.okhttp)

    // TRON SDK
    implementation(libs.trident)
    implementation(libs.kotlin.bip39)
    implementation(files("libs/bitcoinj-core-0.17-SNAPSHOT.jar"))

    // gRPC (required by trident)
    implementation(libs.grpc.okhttp)
    implementation(libs.grpc.protobuf)
    implementation(libs.grpc.stub)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
}
