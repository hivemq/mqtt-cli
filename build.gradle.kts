import com.netflix.gradle.plugins.packaging.CopySpecEnhancement
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask
import org.redline_rpm.header.Flags
import org.redline_rpm.header.Os
import org.redline_rpm.header.RpmType
import org.redline_rpm.payload.Directive
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*

plugins {
    java
    application
    alias(libs.plugins.shadow)
    alias(libs.plugins.defaults)
    alias(libs.plugins.nebula.ospackage)
    alias(libs.plugins.launch4j)
    alias(libs.plugins.oci)
    alias(libs.plugins.ociVersionCatalog)
    alias(libs.plugins.openapi.generator)
    alias(libs.plugins.license)
    alias(libs.plugins.forbiddenApis)
    alias(libs.plugins.githubRelease)
    alias(libs.plugins.gitPublish)
    alias(libs.plugins.graalvm.native)
    alias(libs.plugins.spotless)
    id("com.hivemq.cli.native-image")
}

// ******************** metadata ********************

val prevVersion = "4.57.0"
version = "4.58.0"
group = "com.hivemq"
description = "MQTT CLI is a tool that provides a feature rich command line interface for connecting, " + //
        "publishing, subscribing, unsubscribing and disconnecting " + //
        "various MQTT clients simultaneously and supports  MQTT 5.0 and MQTT 3.1.1 "

application {
    mainClass = "com.hivemq.cli.MqttCLIMain"
}

// ******************** Java ********************

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

tasks.compileJava {
    javaCompiler = javaToolchains.compilerFor {
        languageVersion = JavaLanguageVersion.of(11)
    }
}

tasks.jar {
    manifest.attributes(
        "Built-JDK" to System.getProperty("java.version"),
        "Implementation-Title" to "MQTT CLI",
        "Implementation-Version" to provider { project.version.toString() },
        "Implementation-Vendor" to "HiveMQ GmbH",
        "Specification-Title" to "MQTT CLI",
        "Specification-Version" to provider { project.version.toString() },
        "Specification-Vendor" to "HiveMQ GmbH",
        "Main-Class" to application.mainClass,
        "Built-Date" to SimpleDateFormat("yyyy-MM-dd").format(Date()),
    )
}

tasks.jar {
    archiveClassifier = "plain"
}

tasks.shadowJar {
    archiveClassifier = ""
}

// ******************** dependencies ********************

repositories {
    mavenCentral()
}

dependencies {
    annotationProcessor(libs.dagger.compiler)
    annotationProcessor(libs.picocli.codegen)

    compileOnly(libs.graalvm.nativeImage.svm)

    implementation(libs.javax.annotation.api)
    implementation(libs.jetbrains.annotations)
    implementation(libs.swagger.annotations)

    implementation(libs.jline)
    implementation(libs.jline.picocli)
    implementation(libs.picocli)
    implementation(libs.picocli.codegen)

    implementation(enforcedPlatform(libs.netty.bom))
    implementation(platform(libs.hivemq.mqttClientEpoll))
    implementation(platform(libs.hivemq.mqttClientWebsocket))
    implementation(libs.hivemq.mqttClient)

    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)
    implementation(libs.okhttp.loggingInterceptor)

    implementation(libs.apache.commonsIO)
    implementation(libs.apache.commonsLang)
    implementation(platform(libs.bouncycastle.bom))
    implementation(libs.bouncycastle.pkix)
    implementation(libs.bouncycastle.prov)
    implementation(libs.dagger)
    implementation(libs.gson)
    implementation(libs.gsonFire)
    implementation(libs.guava)
    implementation(libs.jsr305)
    implementation(libs.openCsv)
    implementation(libs.tinylog.api)
    implementation(libs.tinylog.impl)
}

// ******************** OpenAPI ********************

val hivemqOpenApi: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val hivemqOpenApiFromProject: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named("open-api"))
    }
}

val swarmOpenApi: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val swarmOpenApiFromProject: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named("open-api"))
    }
}

dependencies {
    hivemqOpenApi(files("specs/hivemq-openapi.yaml"))
    swarmOpenApi(files("specs/hivemq-swarm-openapi.yaml"))

    hivemqOpenApiFromProject(libs.hivemq.enterprise)
    swarmOpenApiFromProject(libs.hivemq.swarm)
}

val generateHivemqOpenApi by tasks.registering(GenerateTask::class) {
    group = "openapi"
    generatorName = "java"
    inputSpec = layout.file(hivemqOpenApi.elements.map { it.single().asFile })
    outputDir = layout.buildDirectory.dir("tmp/$name")
    cleanupOutput = true

    apiPackage = "com.hivemq.cli.openapi.hivemq"
    modelPackage = "com.hivemq.cli.openapi.hivemq"
    modelNamePrefix = "HivemqOpenapi"
    configOptions.put("hideGenerationTimestamp", "true")
    configOptions.put("openApiNullable", "false")

    val outputSrcDir = layout.buildDirectory.dir("generated/openapi/hivemq/java")
    outputs.dir(outputSrcDir).withPropertyName("outputSrcDir")
    outputs.cacheIf { true }

    doLast {
        outputSrcDir.get().asFile.deleteRecursively()
        outputDir.get().asFile.resolve("src/main/java").copyRecursively(outputSrcDir.get().asFile)
        outputDir.get().asFile.deleteRecursively()
    }
}

val generateSwarmOpenApi by tasks.registering(GenerateTask::class) {
    group = "openapi"
    generatorName = "java"
    inputSpec = layout.file(swarmOpenApi.elements.map { it.single().asFile })
    outputDir = layout.buildDirectory.dir("tmp/$name")
    cleanupOutput = true

    apiPackage = "com.hivemq.cli.openapi.swarm"
    modelPackage = "com.hivemq.cli.openapi.swarm"
    configOptions.put("hideGenerationTimestamp", "true")
    configOptions.put("openApiNullable", "false")

    val outputSrcDir = layout.buildDirectory.dir("generated/openapi/swarm/java")
    outputs.dir(outputSrcDir).withPropertyName("outputSrcDir")
    outputs.cacheIf { true }

    doLast {
        outputSrcDir.get().asFile.deleteRecursively()
        val path = apiPackage.get().replace('.', '/')
        outputDir.get().asFile.resolve("src/main/java/$path").copyRecursively(outputSrcDir.get().asFile.resolve(path))
        outputDir.get().asFile.deleteRecursively()
    }
}

sourceSets.main {
    java {
        srcDir(generateHivemqOpenApi)
        srcDir(generateSwarmOpenApi)
    }
}

tasks.register<Sync>("updateOpenApiSpecs") {
    group = "openapi"
    from(hivemqOpenApiFromProject) { rename { "hivemq-openapi.yaml" } }
    from(swarmOpenApiFromProject) { rename { "hivemq-swarm-openapi.yaml" } }
    into("specs")
}

// ******************** test ********************

// see https://javadoc.io/doc/org.mockito/mockito-core/latest/org.mockito/org/mockito/Mockito.html#0.3
val mockitoAgent = configurations.create("mockitoAgent") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies {
    mockitoAgent(libs.mockito) { isTransitive = false }
}
class MockitoAgentArgumentProvider(@get:Classpath val agentJar: FileCollection) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-javaagent:${agentJar.singleFile}")
}

@Suppress("UnstableApiUsage") //
testing {
    suites {
        withType<JvmTestSuite> {
            useJUnitJupiter(libs.versions.junit.jupiter)
            targets.configureEach {
                testTask {
                    jvmArgumentProviders.add(MockitoAgentArgumentProvider(mockitoAgent))
                    // see https://netty.io/wiki/java-24-and-sun.misc.unsafe.html
                    jvmArgs("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
                }
            }
        }

        @Suppress("unused")
        val test by getting(JvmTestSuite::class) {
            dependencies {
                implementation(libs.mockito)
                implementation(platform(libs.okhttp.bom))
                implementation(libs.okhttp.mockWebserver)
            }
        }

        val integrationTest by registering(JvmTestSuite::class) {
            dependencies {
                runtimeOnly(libs.junit.platformLauncher)

                implementation(libs.awaitility)
                implementation(libs.gradleOci.junitJupiter)
                implementation(libs.mockito)
                implementation(libs.testcontainers.hivemq)
                implementation(libs.testcontainers.junitJupiter)

                implementation(libs.dagger)
                implementation(libs.gson)
                implementation(libs.hivemq.mqttClient)
                implementation(libs.okhttp)
                implementation(libs.openCsv)
                implementation(libs.picocli)
                implementation(libs.tinylog.api)
                implementation(platform(libs.okhttp.bom))
                implementation(project())
            }

            oci.of(this) {
                imageDependencies {
                    runtime("hivemq:hivemq4:latest") { isChanging = true }
                    runtime("hivemq:hivemq-swarm:latest") { isChanging = true }
                }
                val linuxAmd64 = platformSelector(platform("linux", "amd64"))
                val linuxArm64v8 = platformSelector(platform("linux", "arm64", "v8"))
                platformSelector = if (System.getenv("CI_RUN") != null) linuxAmd64 else linuxAmd64.and(linuxArm64v8)
            }
        }

        val systemTest by registering(JvmTestSuite::class) {
            targets {
                all {
                    testTask {
                        systemProperties["junit.jupiter.testinstance.lifecycle.default"] = "per_class"
                    }
                }
                named("systemTest") {
                    testTask {
                        dependsOn(tasks.shadowJar)
                        systemProperties["cliExec"] = "${javaLauncher.get().executablePath.asFile.absolutePath} -jar ${
                            tasks.shadowJar.get().archiveFile.get()
                        }"
                    }
                }
                register("systemTestNative") {
                    testTask {
                        dependsOn(tasks.nativeCompile)
                        systemProperties["cliExec"] = tasks.nativeCompile.get().outputFile.get().toString()
                    }
                }
            }

            dependencies {
                implementation(libs.awaitility)
                implementation(libs.gradleOci.junitJupiter)
                implementation(libs.hivemq.communityEditionEmbedded)
                implementation(libs.junit.pioneer)
                implementation(libs.junit.platformLauncher)
                implementation(libs.testcontainers)

                implementation(libs.apache.commonsIO)
                implementation(libs.gson)
                implementation(libs.guava)
                implementation(libs.hivemq.mqttClient)
            }

            oci.of(this) {
                imageDependencies {
                    runtime(project()).tag("latest")
                }
                val linuxAmd64 = platformSelector(platform("linux", "amd64"))
                val linuxArm64v8 = platformSelector(platform("linux", "arm64", "v8"))
                platformSelector = if (System.getenv("CI_RUN") != null) linuxAmd64 else linuxAmd64.and(linuxArm64v8)
            }
        }

        tasks.named("check") {
            dependsOn(integrationTest, systemTest)
        }
    }
}

// ******************** compliance ********************

spotless {
    java {
        targetExclude("**/com/hivemq/cli/openapi/**")
        licenseHeaderFile(rootDir.resolve("HEADER"))
    }
}

// the file name of the shaded jar, under which the zips, the packages and the image ship the CLI
val shippedJarName = "${project.name}-${project.version}.jar"

hivemqLicense {
    projectName.set("MQTT CLI")
    thirdPartyLicenseDirectory.set(layout.projectDirectory.dir("src/distribution/third-party-licenses"))
    overriddenLicenses.set(
        mapOf(
            "org.jline:jline" to "BSD-3-Clause",
            "org.jline:jline-builtins" to "BSD-3-Clause",
            "org.jline:jline-console" to "BSD-3-Clause",
            "org.jline:jline-console-ui" to "BSD-3-Clause",
            "org.jline:jline-native" to "BSD-3-Clause",
            "org.jline:jline-picocli" to "BSD-3-Clause",
            "org.jline:jline-reader" to "BSD-3-Clause",
            "org.jline:jline-shell" to "BSD-3-Clause",
            "org.jline:jline-style" to "BSD-3-Clause",
            "org.jline:jline-terminal" to "BSD-3-Clause",
        )
    )
    // the shaded jar's name, which the image also gives the plain jar it ships
    sbomArtifactFileName.set(shippedJarName)
    // the CLI's own license, written on the SBOM's top-level component
    sbomLicenseName.set("Apache-2.0")
    sbomLicenseUrl.set("https://www.apache.org/licenses/LICENSE-2.0")
}

forbiddenApis {
    bundledSignatures = setOf("jdk-deprecated", "jdk-non-portable", "jdk-reflection")
}

tasks.forbiddenApisMain {
    exclude("**/LoggingBootstrap.class")
}

tasks.forbiddenApisTest { enabled = false }

tasks.named("forbiddenApisIntegrationTest") { enabled = false }

// ******************** Graal ********************

// In order to run the native tasks the Graal environment must be installed first.
// This can be done with the "installNativeImageTooling" Task.
// Unfortunately, this is not able to be a task dependency as it uses the Gradle Java provisioning service which only
// checks for Java installations prior the execution.

cliNative {
    graalVersion = libs.versions.graalvm.community
}
val graalJavaVersion = libs.versions.graalvm.community.get().substringBefore(".")

// Reflection configuration files are currently created manually with the command: ./gradlew -Pagent agentMainRun --stacktrace
// This yields an exception as the Graal plugin is currently quite buggy. The files are created nonetheless.
// build/native/agent-output/agentMainRun/session-*****-*Date*T*Time*Z -> src/main/resources/META-INF/native-image
val agentMainRun by tasks.registering(JavaExec::class) {
    group = "native"

    val launcher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(graalJavaVersion)
        vendor = JvmVendorSpec.GRAAL_VM
    }
    javaLauncher = launcher
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "com.hivemq.cli.graal.NativeMain"
}

val nativeImageOptions by graalvmNative.binaries.named("main") {
    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(graalJavaVersion)
        vendor = JvmVendorSpec.GRAAL_VM
    }
    buildArgs.add("-Dio.netty.noUnsafe=true")
    buildArgs.add("-Dio.netty.jfr.enabled=false")
    buildArgs.add("--no-fallback")
    buildArgs.add("--enable-https")
    buildArgs.add("--features=com.hivemq.cli.graal.BouncyCastleFeature")
    buildArgs.add(
        "--initialize-at-build-time=" +
                "io.netty.buffer.AbstractByteBufAllocator," +
                "io.netty.util.CharsetUtil," +
                "io.netty.util.ReferenceCountUtil," +
                "io.netty.util.ResourceLeakDetector," +
                "io.netty.util.ResourceLeakDetector\$Level," +
                "io.netty.util.internal.CleanerJava25," +
                "io.netty.util.internal.PlatformDependent," +
                "io.netty.util.internal.PlatformDependent0," +
                "io.netty.util.internal.PlatformDependent\$1," +
                "io.netty.util.internal.PlatformDependent\$2," +
                "io.netty.util.internal.SystemPropertyUtil," +
                "io.netty.util.internal.logging.JdkLogger," +
                "io.netty.util.internal.shaded.org.jctools.queues.BaseMpscLinkedArrayQueue," +
                "io.netty.util.internal.shaded.org.jctools.queues.BaseSpscLinkedArrayQueue," +
                "io.netty.util.internal.shaded.org.jctools.util.UnsafeAccess," +
                "org.bouncycastle," +
                "org.jctools.queues.BaseMpscLinkedArrayQueue," +
                "org.jctools.queues.BaseSpscLinkedArrayQueue," +
                "org.jctools.util.UnsafeAccess"
    )
    buildArgs.add(
        "--initialize-at-run-time=" +
                "io.netty," +
                "io.netty.bootstrap," +
                "io.netty.channel," +
                "io.netty.handler.codec," +
                "io.netty.handler.codec.http," +
                "io.netty.handler.proxy," +
                "io.netty.handler.ssl," +
                "io.netty.internal.tcnative," +
                "io.netty.resolver," +
                "io.netty.util," +
                "io.netty.util.concurrent," +
                "org.bouncycastle.jcajce.provider.drbg.DRBG\$Default," +
                "org.bouncycastle.jcajce.provider.drbg.DRBG\$NonceAndIV," +
                "org.tinylog," +
                "org.tinylog.configuration," +
                "org.tinylog.converters," +
                "org.tinylog.core," +
                "org.tinylog.format," +
                "org.tinylog.path," +
                "org.tinylog.pattern," +
                "org.tinylog.policies," +
                "org.tinylog.provider," +
                "org.tinylog.runtime," +
                "org.tinylog.throwable," +
                "org.tinylog.writers," +
                "org.tinylog.writers.raw"
    )
}

graalvmNative {
    toolchainDetection = false
    agent {
        defaultMode = "standard"
        tasksToInstrumentPredicate.set { t -> t == agentMainRun.get() }
    }
    binaries {
        nativeImageOptions
    }
}

// ******************** Homebrew package & formula ********************

val buildBrewZip by tasks.registering(Zip::class) {

    archiveClassifier = "brew"
    destinationDirectory = layout.buildDirectory.dir("packages/homebrew")

    into("brew") {
        from(tasks.shadowJar)
        from("packages/homebrew/mqtt") {
            filePermissions { unix(0b111_101_101) }
        }
    }
    from("LICENSE") {
        into("licenses")
    }
    // the SBOM of the shaded jar
    from(tasks.generateSbom) {
        into("sbom")
    }
}

val buildBrewFormula by tasks.registering {
    val inputFile = layout.projectDirectory.file("packages/homebrew/mqtt-cli.rb")
    inputs.file(inputFile).withPropertyName("inputFile").withPathSensitivity(PathSensitivity.NONE)
    val description = provider { project.description!! }
    inputs.property("description", description)
    val version = provider { project.version.toString() }
    inputs.property("version", version)
    val archiveFileName = buildBrewZip.flatMap { it.archiveFileName }
    inputs.property("archiveFileName", archiveFileName)
    val archiveFile = buildBrewZip.flatMap { it.archiveFile }
    inputs.file(archiveFile).withPropertyName("archiveFile").withPathSensitivity(PathSensitivity.NONE)
    val outputFile = layout.buildDirectory.file("packages/homebrew/mqtt-cli.rb")
    outputs.file(outputFile).withPropertyName("outputFile")
    doLast {
        val archiveBytes = archiveFile.get().asFile.readBytes()
        val archiveDigest = MessageDigest.getInstance("SHA-256").digest(archiveBytes)
        val archiveChecksum = archiveDigest.fold("") { string, b -> string + "%02x".format(b) }
        val content = inputFile.asFile.readText() //
            .replace("@@description@@", description.get()) //
            .replace("@@version@@", version.get()) //
            .replace("@@filename@@", archiveFileName.get()) //
            .replace("@@shasum@@", archiveChecksum)
        outputFile.get().asFile.writeText(content)
    }
}

// ******************** Debian and RPM packages ********************

ospackage {
    packageName = project.name
    version = project.version.toString()

    url = "https://www.hivemq.com/"

    summary = "MQTT Command Line Interface for interacting with a MQTT broker"
    license = "apache2"
    packager = ""
    vendor = "HiveMQ GmbH"

    os = Os.LINUX
    type = RpmType.BINARY

    user = "root"
    permissionGroup = "root"

    val destinationPath = "/opt/$packageName"
    into(destinationPath)
    from(tasks.shadowJar)
    val jarFileName = tasks.shadowJar.flatMap { it.archiveFileName }
    from("packages/linux/mqtt", closureOf<CopySpec> {
        filePermissions { unix(0b111_101_101) }
        filter { it.replace("@@jarPath@@", "$destinationPath/${jarFileName.get()}") }
    })
    from("LICENSE", closureOf<CopySpec> {
        into("licenses")
        CopySpecEnhancement.fileType(this, Directive.LICENSE)
    })
    // the SBOM of the shaded jar
    from(tasks.generateSbom, closureOf<CopySpec> {
        into("sbom")
    })

    link("/usr/bin/mqtt", "$destinationPath/mqtt", 0b111_101_101)
}

tasks.buildDeb {
    requires("java8-runtime").or("java8-runtime-headless")
}

tasks.buildRpm {
    release = "1"
    requires("jre", "1.8.0", Flags.GREATER or Flags.EQUAL)
}

val buildDebianPackage by tasks.registering {
    val inputFile = tasks.buildDeb.flatMap { it.archiveFile }
    inputs.file(inputFile).withPropertyName("inputFile").withPathSensitivity(PathSensitivity.NONE)
    val outputFile = layout.buildDirectory.file(provider { "packages/debian/${project.name}-${project.version}.deb" })
    outputs.file(outputFile).withPropertyName("outputFile")
    doLast {
        inputFile.get().asFile.copyTo(outputFile.get().asFile, true)
    }
}

val buildRpmPackage by tasks.registering {
    val inputFile = tasks.buildRpm.flatMap { it.archiveFile }
    inputs.file(inputFile).withPropertyName("inputFile").withPathSensitivity(PathSensitivity.NONE)
    val outputFile = layout.buildDirectory.file(provider { "packages/rpm/${project.name}-${project.version}.rpm" })
    outputs.file(outputFile).withPropertyName("outputFile")
    doLast {
        inputFile.get().asFile.copyTo(outputFile.get().asFile, true)
    }
}

// ******************** Windows ZIP ********************

launch4j {
    headerType = "console"
    mainClassName = application.mainClass
    icon = "$projectDir/icons/05-mqtt-cli-icon.ico"
    setJarTask(tasks.shadowJar.map { it })
    copyConfigurable = emptyList<Any>()
    copyright = "Copyright 2019-present HiveMQ and the HiveMQ Community"
    companyName = "HiveMQ GmbH"
    downloadUrl = "https://openjdk.java.net/install/"
    jreMinVersion = "1.8"
    windowTitle = "MQTT CLI"
    version = provider { project.version.toString() }
    textVersion = provider { project.version.toString() }
}

val buildWindowsZip by tasks.registering(Zip::class) {
    archiveClassifier = "win"
    destinationDirectory = layout.buildDirectory.dir("packages/windows")

    val exeFileName = launch4j.outfile
    from("packages/windows") {
        filter { it.replace("@@exeName@@", exeFileName.get()) }
    }
    from(tasks.createExe.map { it.dest })
    from("LICENSE")
    // the SBOM of the shaded jar inside the executable
    from(tasks.generateSbom) {
        into("sbom")
    }
}

// ******************** packages ********************

val buildPackages by tasks.registering {
    dependsOn(buildBrewFormula, buildDebianPackage, buildRpmPackage, buildWindowsZip)
}

// ******************** attach all packages to the GitHub release ********************

githubRelease {
    token(System.getenv("githubToken"))
    releaseAssets(tasks.shadowJar, tasks.generateSbom, buildBrewZip, buildDebianPackage, buildRpmPackage, buildWindowsZip)
    allowUploadToExisting = true
}

// ******************** update the Homebrew formula with the newly built package ********************

gitPublish {
    repoUri = "https://github.com/hivemq/homebrew-mqtt-cli.git"
    branch = "master"
    commitMessage = "Release version v${project.version}"
    contents.from(buildBrewFormula)
}

// ******************** Docker ********************

oci {
    registries {
        dockerHub {
            optionalCredentials()
        }
        registry("ecrPublic") {
            url = uri("https://public.ecr.aws")
            optionalCredentials()
            exclusiveContent { includeGroup("hivemq.library") }
        }
    }
    imageMapping {
        mapGroup("hivemq.library") {
            toImage(nameSpec("hivemq/library/") + name)
        }
    }
    imageDefinitions.register("main") {
        allPlatforms {
            dependencies {
                runtime(ociImages.eclipse.temurin.oci)
            }
            config {
                entryPoint.add("java")
                // the base image pins Java 25, so both suppression flags are always valid here
                entryPoint.addAll("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
                entryPoint.addAll(application.applicationDefaultJvmArgs)
                entryPoint.addAll("-cp", "/app/classpath/*:/app/libs/*")
                entryPoint.add(application.mainClass)
            }
            layer("libs") {
                contents {
                    into("app/libs") {
                        from(configurations.runtimeClasspath)
                    }
                }
            }
            layer("jar") {
                contents {
                    into("app/classpath") {
                        from(tasks.jar)
                        rename(".*", shippedJarName)
                    }
                }
            }
            layer("resources") {
                contents {
                    into("app") {
                        from("src/distribution")
                    }
                    // the SBOM of the jar, which the image ships under the shaded jar's name
                    into("app/sbom") {
                        from(tasks.generateSbom)
                    }
                }
            }
        }
        specificPlatform(platform("linux", "amd64"))
        specificPlatform(platform("linux", "arm64", "v8"))
    }
}

// ******************** platform distribution ********************

distributions.shadow {
    distributionBaseName = "mqtt-cli"
    contents {
        from("README.txt")
        // the SBOM of the shaded jar, in the zip and so in the HiveMQ distribution built from it
        from(tasks.generateSbom) { into("sbom") }
    }
}

tasks.startShadowScripts {
    applicationName = "mqtt"
    doLast {
        // inject the warning suppressions into the launcher, each guarded by the minimum Java version that
        // recognizes it, so the CLI still starts on its Java 11 baseline (parsed from "java -version")
        // see https://netty.io/wiki/java-24-and-sun.misc.unsafe.html
        val originalUnixScript = unixScript.readText()
        val replacedUnixScript = originalUnixScript
            .replace(Regex("(?m)^DEFAULT_JVM_OPTS=.*$")) {
                it.value +
                        "\n\nJAVA_MAJOR_VERSION=\$(\"\$JAVACMD\" -version 2>&1 | awk -F '\"' '/version/ {print \$2}' | sed 's/\\..*//')" +
                        "\nif [ \"\$JAVA_MAJOR_VERSION\" -ge 17 ]; then" +
                        "\n    DEFAULT_JVM_OPTS=\"\$DEFAULT_JVM_OPTS \\\"--enable-native-access=ALL-UNNAMED\\\"\"" +
                        "\nfi" +
                        "\nif [ \"\$JAVA_MAJOR_VERSION\" -ge 24 ]; then" +
                        "\n    DEFAULT_JVM_OPTS=\"\$DEFAULT_JVM_OPTS \\\"--sun-misc-unsafe-memory-access=allow\\\"\"" +
                        "\nfi"
            }
        check(replacedUnixScript != originalUnixScript) {
            "Launcher flag injection anchor not found in ${unixScript.name}; the Gradle start script template changed"
        }
        val originalWindowsScript = windowsScript.readText()
        val replacedWindowsScript = originalWindowsScript
            .replace(Regex("(?m)^\"%JAVA_EXE%\" %DEFAULT_JVM_OPTS%.*$")) {
                "for /f tokens^=2-2^ delims^=^\" %%j in ('\"%JAVA_EXE%\" -version 2^>^&1') do set \"JAVA_VERSION=%%j\"\r\n" +
                        "for /f \"tokens=1 delims=. \" %%a in (\"%JAVA_VERSION%\") do set \"JAVA_MAJOR_VERSION=%%a\"\r\n" +
                        "if %JAVA_MAJOR_VERSION% GEQ 17 set DEFAULT_JVM_OPTS=%DEFAULT_JVM_OPTS% \"--enable-native-access=ALL-UNNAMED\"\r\n" +
                        "if %JAVA_MAJOR_VERSION% GEQ 24 set DEFAULT_JVM_OPTS=%DEFAULT_JVM_OPTS% \"--sun-misc-unsafe-memory-access=allow\"\r\n\r\n" +
                        it.value
            }
        check(replacedWindowsScript != originalWindowsScript) {
            "Launcher flag injection anchor not found in ${windowsScript.name}; the Gradle start script template changed"
        }
        unixScript.writeText(replacedUnixScript)
        windowsScript.writeText(replacedWindowsScript)
    }
}

tasks.shadowDistZip {
    filesMatching("**/bin/*") {
        permissions { unix(0b111_101_101) }
    }
}

tasks.shadowDistTar {
    filesMatching("**/bin/*") {
        permissions { unix(0b111_101_101) }
    }
}

// ******************** version updating ********************

val updateVersionInFiles by tasks.registering {
    group = "version"
    val filesToUpdate = files("docs/_docs/installation.md")

    doLast {
        filesToUpdate.forEach {
            val text = it.readText()
            val replacedText = text.replace("${prevVersion}(-SNAPSHOT)?".toRegex(), project.version.toString())
            it.writeText(replacedText)
        }
    }
}

// ******************** artifacts ********************

val releaseBinary: Configuration by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named("binary"))
        attribute(Usage.USAGE_ATTRIBUTE, objects.named("release"))
    }
}

artifacts {
    add(releaseBinary.name, tasks.shadowDistZip)
}
