buildscript {
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.10") }
}
plugins { alias(libs.plugins.android.application) apply false }

// JVM-only fixtures reuse production sources without packaging any test code in the APK.
apply(plugin = "org.jetbrains.kotlin.jvm")
val fixtures = extensions.getByType<SourceSetContainer>().create("fixture")
val apiArchive by configurations.creating { isTransitive = false }
val unpackApi by tasks.registering(Sync::class) {
    from(provider { zipTree(apiArchive.singleFile) }) { include("classes.jar") }
    into(layout.buildDirectory.dir("fixture-api"))
}
dependencies {
    add(apiArchive.name, libs.libxposed.api)
    add("fixtureImplementation", files(unpackApi.map { it.destinationDir.resolve("classes.jar") }).builtBy(unpackApi))
}
extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
    sourceSets.named("fixture") {
        kotlin.srcDirs("checks", "app/src/main/kotlin")
    }
}

val verifyHost by tasks.registering(JavaExec::class) {
    group = "verification"
    dependsOn("fixtureClasses")
    classpath = fixtures.runtimeClasspath
    mainClass.set("com.android.bluetooth.ble.app.fastconnect.airpods.HostFixtureKt")
}
tasks.named("check") { dependsOn(verifyHost) }

// Fixtures contain only .kt files and require no Kotlin script engine.
configurations.named("kotlinCompilerPluginClasspathFixture") {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-scripting-compiler-embeddable")
}

