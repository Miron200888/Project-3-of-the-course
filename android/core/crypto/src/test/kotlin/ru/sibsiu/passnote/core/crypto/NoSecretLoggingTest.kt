package ru.sibsiu.passnote.core.crypto

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Проверяет весь код приложения: в нём не должно быть ни одного вызова логирования.
 * Раз логов нет вообще, мастер-пароль, сид-фраза и ключи не могут в них попасть.
 */
class NoSecretLoggingTest {
    private val forbidden =
        listOf(
            "android.util.Log",
            "Log.d(",
            "Log.e(",
            "Log.i(",
            "Log.v(",
            "Log.w(",
            "println(",
            "printStackTrace",
            "Timber.",
        )

    @Test
    fun `application code does not log anything`() {
        val androidRoot =
            generateSequence(File("").absoluteFile) {
                it.parentFile
            }.first { File(it, "settings.gradle.kts").exists() }
        val sources =
            androidRoot
                .walkTopDown()
                .onEnter { it.name != "build" && it.name != ".gradle" }
                .filter { it.isFile && it.extension == "kt" && it.path.replace('\\', '/').contains("/src/main/") }
                .toList()
        assertTrue("Source files were not found from ${androidRoot.path}", sources.size > 20)

        val violations =
            sources.flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    val hit = forbidden.firstOrNull { line.contains(it) }
                    if (hit == null) null else "${file.relativeTo(androidRoot)}:${index + 1} uses $hit"
                }
            }

        assertTrue("Logging calls found:\n" + violations.joinToString("\n"), violations.isEmpty())
    }
}
