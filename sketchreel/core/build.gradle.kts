plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies { testImplementation(kotlin("test")) }
tasks.test {
    useJUnitPlatform()
    // Optional: -PframesDir=<images> -PpreviewOut=<dir> renders sample frames to look at.
    listOf("framesDir", "previewOut").forEach { k -> project.findProperty(k)?.let { systemProperty(k, it) } }
}
