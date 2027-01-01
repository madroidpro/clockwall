package io.github.madroidpro.clockwall

import java.io.File

// Gradle runs tests from the module folder, so the path is relative to android/shared.
actual fun fixture(name: String): String = File("src/commonTest/resources/parity/$name").readText()
