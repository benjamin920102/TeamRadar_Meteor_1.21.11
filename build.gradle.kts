plugins {
    alias(libs.plugins.fabric.loom)
}
base {
    archivesName = properties["archives_base_name"] as String
}
version = libs.versions.mod.version.get()
group = properties["maven_group"] as String

repositories {
    mavenCentral()
    maven { name = "meteor-maven"; url = uri("https://maven.meteordev.org/releases") }
    maven { name = "meteor-maven-snapshots"; url = uri("https://maven.meteordev.org/snapshots") }
    maven { name = "Modrinth"; url = uri("https://api.modrinth.com/maven"); content { includeGroup("maven.modrinth") } }
    maven { name = "Xaero"; url = uri("https://chocolateminecraft.com/maven/"); content { includeGroup("xaero.lib") } }
    maven { name = "XaeroMirror"; url = uri("https://maven.2b2t.vc/xaero"); content { includeGroup("xaero.lib") } }
}

dependencies {
    minecraft(libs.minecraft)
    mappings(variantOf(libs.yarn) { classifier("v2") })
    modImplementation(libs.fabric.loader)
    modImplementation(libs.meteor.client)
    modImplementation(libs.xaero.minimap) { isTransitive = false }
    modImplementation(libs.xaero.lib) { isTransitive = false }
    modImplementation(libs.fabric.api)
    implementation(libs.paho)
    include(libs.paho)
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
    withSourcesJar()
}
sourceSets { named("test") { java.srcDir("tests") } }

tasks {
    processResources {
        val propertyMap = mapOf("version" to project.version, "mc_version" to libs.versions.minecraft.get(), "loader_version" to libs.versions.fabric.loader.get())
        inputs.properties(propertyMap)
        filteringCharset = "UTF-8"
        filesMatching("fabric.mod.json") { expand(propertyMap) }
    }
    jar { from("LICENSE"); from("NOTICE") }
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release = 21
        options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
    }
    // The original protocol checks are a plain Java main, not a JUnit suite.
    // Gradle 9 fails on a test task with compiled classes but no discovered tests.
    test { enabled = false }
    val protocolTest by registering(JavaExec::class) {
        group = "verification"
        description = "Run the original AES-GCM and wire-format checks."
        dependsOn(testClasses)
        classpath = sourceSets["test"].runtimeClasspath
        mainClass.set("ProtocolTest")
        // Optional local test broker: -PtestBrokerPort=1883
        providers.gradleProperty("testBrokerPort").orNull?.let { args(it) }
    }
    check { dependsOn(protocolTest) }
}
