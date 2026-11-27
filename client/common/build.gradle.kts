plugins {
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

dependencies {
    implementation("com.google.code.gson:gson:2.11.0")
    compileOnly(files("../libs/jump3r-1.0.5.jar"))
    runtimeOnly(files("../libs/jump3r-1.0.5.jar"))
}

application {
    mainClass = "com.allmusicbili.tools.BiliCli"
}
