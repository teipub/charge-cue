package io.teipub.chargecue.provider

import io.teipub.chargecue.i18n.EnStrings
import io.teipub.chargecue.i18n.I18n
import io.teipub.chargecue.i18n.KoStrings
import io.teipub.chargecue.platform.WindowsRunKey
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CommandRunnerI18nTest {
    private fun <T> withStrings(strings: io.teipub.chargecue.i18n.Strings, block: () -> T): T {
        val saved = I18n.strings
        I18n.strings = strings
        try {
            return block()
        } finally {
            I18n.strings = saved
        }
    }

    @Test
    fun missingCommandMessageFollowsLanguage() {
        val missing = listOf("chargecue-no-such-command-xyz")
        withStrings(EnStrings) {
            val e = assertFailsWith<CommandException> { runBlocking { CommandRunner.run(missing) } }
            assertTrue(e.message!!.startsWith("Can't run:"), e.message)
        }
        withStrings(KoStrings) {
            val e = assertFailsWith<CommandException> { runBlocking { CommandRunner.run(missing) } }
            assertTrue(e.message!!.startsWith("실행 불가:"), e.message)
        }
    }

    @Test
    fun allSourcesFailedAndRegFailureInEnglish() = withStrings(EnStrings) {
        val provider = CompositeBatteryProvider(listOf(CommandSource("x", listOf("chargecue-no-such-command-xyz")) { emptyList() }))
        val result = runBlocking { provider.fetch() }
        assertTrue(result.exceptionOrNull()!!.message!!.startsWith("All sources failed"))
        val e = assertFailsWith<IllegalStateException> { WindowsRunKey("C:\\a.exe") { 1 }.setEnabled(true) }
        assertTrue(e.message!!.contains("exit code 1"))
    }
}
