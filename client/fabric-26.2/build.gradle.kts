plugins {
    id("fabric-loom") version "1.17-SNAPSHOT"
}

version = "1.1.0"
group = "com.allmusicbili"
base {
    archivesName.set("allmusic-bili-fabric-26.2")
}

repositories {
    maven {
        url = uri("${gradle.gradleUserHomeDir}/caches/fabric-loom/minecraftMaven")
    }
    mavenCentral()
    maven("https://maven.fabricmc.net/")
}

dependencies {
    minecraft("com.mojang:minecraft:26.2")
    mappings(loom.layered { mappings(file("empty.tiny")) })
    modImplementation("net.fabricmc:fabric-loader:0.19.3")
    modImplementation("net.fabricmc.fabric-api:fabric-api:0.152.1+26.2")
    compileOnly(project(":stubs"))
    implementation(files("../libs/jump3r-1.0.5.jar"))
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

sourceSets {
    main {
        // The shared UI layer targets older Minecraft input APIs. This module
        // supplies its own ScreenHooks/SeekSlider for the 1.21.11 input API.
        java.srcDirs("../common/src/main/java", "../common/src/mixin/java", "src/main/java")
        // 26.2 使用模块专属 src/main/resources/allmusic_bili.mixins.json（JAVA_25）
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
    options.encoding = "UTF-8"
}

tasks.jar {
    from(zipTree("../libs/jump3r-1.0.5.jar")) {
        exclude("META-INF/**")
    }
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") {
        expand("version" to project.version)
    }
}
