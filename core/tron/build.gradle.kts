plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.android.built.in1.kotlin)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

val dnsName = Regex("(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z][a-zA-Z0-9-]{0,62}")

fun isTlsTarget(target: String): Boolean {
    val host = target.substringBeforeLast(':')
    val port = target.substringAfterLast(':', "")

    return host.length <= 253 && dnsName.matches(host) &&
        port.all(Char::isDigit) && port.toIntOrNull() in 1..65535
}

val backupGrpc = providers.gradleProperty("tronBackupGrpc").orElse("").get()
val backupSolidityGrpc = providers.gradleProperty("tronBackupSolidityGrpc").orElse("").get()
val trustedSolidityGrpc = providers.gradleProperty("tronTrustedSolidityGrpc")
    .orElse("tron-solidity.profpay.me:443").get()
val trustedBackupSolidityGrpc = providers.gradleProperty("tronTrustedBackupSolidityGrpc").orElse("").get()

require(
    (backupGrpc.isEmpty() && backupSolidityGrpc.isEmpty()) ||
        (isTlsTarget(backupGrpc) && isTlsTarget(backupSolidityGrpc))
) { "Configure both TRON backup gRPC endpoints as TLS DNS name:port (1..65535), or leave both empty" }
require(isTlsTarget(trustedSolidityGrpc)) {
    "Set tronTrustedSolidityGrpc to a TLS DNS name:port (1..65535)"
}
require(trustedBackupSolidityGrpc.isEmpty() || isTlsTarget(trustedBackupSolidityGrpc)) {
    "Set tronTrustedBackupSolidityGrpc to a TLS DNS name:port (1..65535), or leave it empty"
}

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
        buildConfigField("String", "TRON_TRUSTED_SOLIDITY_GRPC", "\"$trustedSolidityGrpc\"")
        buildConfigField("String", "TRON_TRUSTED_BACKUP_SOLIDITY_GRPC", "\"$trustedBackupSolidityGrpc\"")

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
    implementation(libs.trident) {
        exclude(group = "io.grpc", module = "grpc-netty")
        exclude(group = "io.grpc", module = "grpc-netty-shaded")
    }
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
