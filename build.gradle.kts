plugins {
    id("com.android.application") version "8.11.0" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
}

// Redirect build outputs to an ASCII temp path on Windows non-ASCII directories (avoids JVM/AAPT2 classpath mojibake)
if (rootDir.absolutePath.any { it.code > 127 }) {
    allprojects {
        layout.buildDirectory.set(
            file("${System.getProperty("java.io.tmpdir")}/TypewriterIMEBuild/${project.name}")
        )
    }
}

