plugins {
    id("java")
    id("application")
}

group = "org.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.rocksdb:rocksdbjni:9.1.1")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.15.0")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.15.0")
    implementation("org.zeromq:jeromq:0.6.0")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-smile:2.15.0")
    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

}

tasks.test {
    useJUnitPlatform()
}
application {
    mainClass.set("sdle.shopping_list.Main")
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "sdle.shopping_list.Main"
    }

    // crucial: prevents errors when multiple jars define the same file
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    // Embed all dependencies
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) })

    // Exclude signature files from dependencies (like RocksDB),
    // otherwise java -jar will fail with "Invalid signature file digest"
    exclude("META-INF/*.RSA", "META-INF/*.SF", "META-INF/*.DSA")
}