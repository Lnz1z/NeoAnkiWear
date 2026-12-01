import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

fun registerInstallBothTask(taskName: String, variant: String, descriptionText: String) {
    val capVariant = variant.replaceFirstChar { it.uppercaseChar() }
    tasks.register(taskName) {
        group = "deployment"
        description = descriptionText
        dependsOn(":mobile:assemble$capVariant", ":wear:assemble$capVariant")

        doLast {
            val localProps = Properties().apply {
                val file = rootProject.file("local.properties")
                if (file.exists()) file.inputStream().use { load(it) }
            }
            val sdkDir = localProps.getProperty("sdk.dir")
                ?: System.getenv("ANDROID_HOME")
                ?: System.getenv("ANDROID_SDK_ROOT")
                ?: error("Android SDK не найден (проверьте local.properties или ANDROID_HOME)")

            val isWindows = System.getProperty("os.name").lowercase().contains("win")
            val adbExe = File(sdkDir, "platform-tools/${if (isWindows) "adb.exe" else "adb"}")
            require(adbExe.exists()) { "adb не найден по пути: ${adbExe.absolutePath}" }

            fun runAdb(vararg args: String): String {
                val process = ProcessBuilder(listOf(adbExe.absolutePath) + args)
                    .redirectErrorStream(true)
                    .start()
                val out = process.inputStream.bufferedReader().readText()
                val code = process.waitFor()
                if (code != 0) {
                    error("Команда adb ${args.joinToString(" ")} завершилась с кодом $code:\n$out")
                }
                return out
            }

            val devicesOut = runAdb("devices")
            val serials = devicesOut.lineSequence()
                .drop(1)
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("*") }
                .mapNotNull { line ->
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 2 && parts[1] == "device") parts[0] else null
                }
                .toList()

            if (serials.isEmpty()) {
                error("Нет подключённых устройств ADB. Подключите телефон и/или часы (USB или Wi-Fi ADB).")
            }

            val mobileApk = rootProject.file("mobile/build/outputs/apk/$variant/mobile-$variant.apk")
            val wearApk = rootProject.file("wear/build/outputs/apk/$variant/wear-$variant.apk")

            var installedPhone = 0
            var installedWatch = 0

            for (serial in serials) {
                val characteristics = runCatching {
                    runAdb("-s", serial, "shell", "getprop", "ro.build.characteristics")
                }.getOrDefault("")
                val model = runCatching {
                    runAdb("-s", serial, "shell", "getprop", "ro.product.model").trim()
                }.getOrDefault(serial)

                val isWatch = characteristics.contains("watch", ignoreCase = true)
                if (isWatch) {
                    logger.lifecycle("⌚ Установка :wear ($variant) на часы $model ($serial)...")
                    runAdb("-s", serial, "install", "-r", wearApk.absolutePath)
                    runCatching {
                        runAdb("-s", serial, "shell", "am", "start", "-n", "com.ankiwear.app/com.ankiwear.wear.MainActivity")
                    }
                    installedWatch++
                } else {
                    logger.lifecycle("📱 Установка :mobile ($variant) на телефон $model ($serial)...")
                    runAdb("-s", serial, "install", "-r", mobileApk.absolutePath)
                    runCatching {
                        runAdb("-s", serial, "shell", "am", "start", "-n", "com.ankiwear.app/com.ankiwear.mobile.MainActivity")
                    }
                    installedPhone++
                }
            }

            logger.lifecycle("✓ Готово ($variant)! Телефонов: $installedPhone, часов: $installedWatch.")
            if (installedPhone == 0) logger.warn("⚠ Телефон не обнаружен среди подключённых ADB-устройств.")
            if (installedWatch == 0) logger.warn("⚠ Часы Wear OS не обнаружены среди подключённых ADB-устройств.")
        }
    }
}

registerInstallBothTask(
    taskName = "installBothRelease",
    variant = "release",
    descriptionText = "Собирает быстрые R8 release-APK и устанавливает на телефон и часы (рекомендуется для Galaxy Watch)"
)

registerInstallBothTask(
    taskName = "installBothDebug",
    variant = "debug",
    descriptionText = "Собирает debug-APK и устанавливает на телефон и часы"
)
