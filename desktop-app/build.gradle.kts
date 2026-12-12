plugins {
    kotlin("jvm")
    application
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core"))
    implementation("org.xerial:sqlite-jdbc:3.47.1.0")
}

application {
    mainClass.set("com.ledger.desktop.MainKt")
}
