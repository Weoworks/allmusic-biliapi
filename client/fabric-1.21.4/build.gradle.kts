plugins {
    id("fabric-loom") version "1.17-SNAPSHOT"
}

version = "1.1.0"
group = "com.allmusicbili"
base {
    archivesName.set("allmusic-bili-fabric-1.21.4")
}

repositories {
    maven {
        url = uri("${gradle.gradleUserHomeDir}/caches/fabric-loom/minecraftMaven")
    }
    mavenCentral()
    maven("https://maven.fabricmc.net/")
}

dependencies {
    minecraft("com.mojang:minecraft:1.21.4")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:0.19.3")
    modImplementation("net.fabricmc.fabric-api:fabric-api:0.119.4+1.21.4")
    compileOnly(project(":stubs"))
    implementation(files("../libs/jump3r-1.0.5.jar"))
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

sourceSets {
    main {
        java.srcDirs("../common/src/main/java", "../common/src/mixin/java", "../platform-common/src/main/java")
        resources.srcDirs("../common/src/main/resources")
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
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
