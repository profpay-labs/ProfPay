import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import com.android.build.api.variant.ScopedArtifacts
import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport
import org.jetbrains.kotlin.gradle.tasks.KotlinCompileTool

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    jacoco
    id("com.android.application") version "9.2.0" apply false
    id("com.google.dagger.hilt.android") version "2.59.2" apply false
    id("com.google.devtools.ksp") version "2.3.6" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.21" apply false
    id("com.google.protobuf") version "0.9.5" apply false
    id("org.jetbrains.kotlin.jvm") version "2.3.21" apply false
    id("org.sonarqube") version "7.5.0.8588"
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.android.built.in1.kotlin) apply false
}

val coverageXml = layout.buildDirectory.file("reports/jacoco/coverage/coverage.xml")

sonar {
    properties {
        property("sonar.projectKey", "profpay-wallet")
        property("sonar.projectName", "ProfPay Wallet")
        // The default Gradle version is not a release in SonarQube's Previous Version history.
        property("sonar.projectVersion", project.version.toString().takeUnless { it == Project.DEFAULT_VERSION }.orEmpty())
        // The scanner discovers sources inside each Gradle module separately.
        property("sonar.sources", ".github/workflows,docker,gradle,scripts,build.gradle.kts,settings.gradle.kts")
        property("sonar.tests", fileTree("scripts") { include("test_*.py") }.files)
        property("sonar.exclusions", listOf(
            "**/build/**", "**/.gradle/**", "**/schemas/**", "**/local.properties",
            "scripts/test_*.py", "scripts/tron-tls/TronTlsInstrumentation.java",
        ).joinToString(","))
    }
}

allprojects {
    sonar {
        properties {
            property("sonar.coverage.jacoco.xmlReportPaths", coverageXml.get().asFile.absolutePath)
        }
    }
}

if (providers.gradleProperty("profpayVerificationBuild").map(String::toBooleanStrict).getOrElse(false)) {
    val jacocoVersion = "0.8.15"
    val androidCoverage = providers.gradleProperty("profpayAndroidCoverage")
        .map(String::toBooleanStrict)
        .getOrElse(false)
    val instrumentedModules = setOf(":app", ":core:database", ":core:security", ":data:transfer", ":feature:transfer")

    jacoco {
        toolVersion = jacocoVersion
    }

    val productionClasses = files()

    if (androidCoverage) {
        subprojects {
            fun configureCoverage(components: AndroidComponentsExtension<*, *, *>) {
                if (path in instrumentedModules) {
                    extensions.getByType<CommonExtension>().apply {
                        testCoverage.jacocoVersion = jacocoVersion
                        buildTypes.named("debug") { enableAndroidTestCoverage = true }
                    }
                }

                components.onVariants(components.selector().withName("debug")) { variant ->
                    val bytecode = tasks.register<CoverageBytecode>("debugCoverageBytecode")

                    // Offline JaCoCo uses the class IDs after AGP's ASM instrumentation.
                    variant.artifacts.forScope(ScopedArtifacts.Scope.PROJECT)
                        .use(bytecode)
                        .toGet(ScopedArtifact.CLASSES, CoverageBytecode::jars, CoverageBytecode::directories)

                    productionClasses.from(bytecode.flatMap { it.directories })
                    productionClasses.from(bytecode.flatMap { it.jars }.map { jars ->
                        jars.map { moduleJar -> zipTree(moduleJar.asFile) }
                    })
                }
            }

            pluginManager.withPlugin("com.android.application") {
                configureCoverage(extensions.getByType<ApplicationAndroidComponentsExtension>())
            }
            pluginManager.withPlugin("com.android.library") {
                configureCoverage(extensions.getByType<LibraryAndroidComponentsExtension>())
            }
        }
    }

    val coverageReport = tasks.register<JacocoReport>("jacocoCoverageReport") {
        group = "verification"
        description = "Collects JVM unit test coverage and, when requested, Android instrumentation coverage."
        classDirectories.from(productionClasses.asFileTree.matching {
            exclude(
                "**/R.class", "**/R$*.class", "**/BuildConfig.class",
                "**/Dagger*.class", "**/Hilt_*.class", "**/*_Factory.class",
                "**/*_MembersInjector.class", "**/*_GeneratedInjector.class", "**/*_HiltModules*.class",
                "hilt_aggregated_deps/**", "dagger/hilt/internal/aggregatedroot/codegen/**",
            )
        })
        reports {
            xml.required.set(true)
            xml.outputLocation.set(coverageXml)
            html.required.set(false)
        }
    }

    subprojects {
        apply(plugin = "jacoco")
        extensions.configure<JacocoPluginExtension> {
            toolVersion = jacocoVersion
        }
    }

    gradle.projectsEvaluated {
        for (module in subprojects) {
            val android = module.plugins.hasPlugin("com.android.application") ||
                module.plugins.hasPlugin("com.android.library")
            if (!android && !module.plugins.hasPlugin("java")) continue

            val testName = if (android) "testDebugUnitTest" else "test"
            val kotlinName = if (android) "compileDebugKotlin" else "compileKotlin"
            val javaName = if (android) "compileDebugJavaWithJavac" else "compileJava"
            val unitTest = module.tasks.named<Test>(testName)
            if (!android || !androidCoverage) {
                module.tasks.withType<KotlinCompileTool>().matching { it.name == kotlinName }.forEach { compile ->
                    productionClasses.from(compile.destinationDirectory)
                }
                module.tasks.withType<JavaCompile>().matching { it.name == javaName }.forEach { compile ->
                    productionClasses.from(compile.destinationDirectory)
                }
            }

            coverageReport.configure {
                dependsOn(unitTest)
                executionData.from(unitTest.map { it.extensions.getByType<JacocoTaskExtension>().destinationFile })
                sourceDirectories.from(module.files("src/main/java", "src/main/kotlin"))

                if (androidCoverage && module.path in instrumentedModules) {
                    val connectedCoverage = module.layout.buildDirectory
                        .dir("outputs/code_coverage/debugAndroidTest/connected")
                        .map { it.asFileTree.matching { include("**/*.ec") } }

                    executionData.from(connectedCoverage)
                    doFirst {
                        check(connectedCoverage.get().files.any { it.length() > 0 }) {
                            "Missing Android test coverage for ${module.path}. Run its connected Debug tests first."
                        }
                    }
                }
            }
        }
    }

    tasks.named("sonar") {
        dependsOn(coverageReport)
    }
}

abstract class CoverageBytecode : DefaultTask() {
    @get:InputFiles abstract val jars: ListProperty<RegularFile>

    @get:InputFiles abstract val directories: ListProperty<Directory>
}
