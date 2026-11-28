plugins {
    java
}

group = "ru.geyserevent"
version = "1.0.0"
description = "PowerNukkitX Bedrock events, exploration and rewards"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.powernukkitx.org/releases")
}

dependencies {
    compileOnly("org.powernukkitx:server:3.0.6")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(21)
}
