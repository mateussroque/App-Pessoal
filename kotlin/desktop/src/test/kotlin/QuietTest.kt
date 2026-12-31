import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

class QuietTest {
    private class Fake(@Volatile var profile: String = QuietHours.OFF) : QuietHours {
        val log = CopyOnWriteArrayList<String>()
        override fun get() = profile
        override fun set(profile: String): Boolean { this.profile = profile; log += profile.substringAfterLast('.'); return true }
    }

    private fun marker() = File.createTempFile("silencio", "").apply { delete() }

    @Test fun `liga com o timer e devolve o som`() {
        val pc = Fake(); val file = marker()
        DesktopQuiet(pc, file).apply { sync(true); sync(true); sync(false); sync(false) }.close()
        assertEquals(listOf("PriorityOnly", "Unrestricted"), pc.log)
        assertFalse(file.exists())
    }

    @Test fun `nao mexe no nao perturbe da propria pessoa`() {
        val pc = Fake(QuietHours.PRIORITY)
        DesktopQuiet(pc, marker()).apply { sync(true); sync(false) }.close()
        assertTrue(pc.log.isEmpty())
    }

    @Test fun `se a pessoa desligar no meio, nao liga de novo`() {
        val pc = Fake(); val file = marker()
        val quiet = DesktopQuiet(pc, file)
        quiet.sync(true)
        while (pc.log.isEmpty()) Thread.sleep(5)
        pc.profile = QuietHours.OFF
        quiet.sync(true); quiet.close()
        assertEquals(listOf("PriorityOnly"), pc.log)
    }

    @Test fun `o aviso do Prumo passa e o silencio volta`() {
        val pc = Fake(); val file = marker()
        val quiet = DesktopQuiet(pc, file)
        var seen = ""
        quiet.sync(true); quiet.letThrough { seen = pc.profile }; quiet.close()
        assertEquals(QuietHours.OFF, seen)
        assertEquals(listOf("PriorityOnly", "Unrestricted", "PriorityOnly", "Unrestricted"), pc.log)
    }

    @Test fun `se o Windows nao responder, tenta de novo depois`() {
        val pc = Fake(QuietHours.PRIORITY); val file = marker().apply { writeText("") }
        var broken = true
        val shaky = object : QuietHours {
            override fun get() = if (broken) null else pc.get()
            override fun set(profile: String) = !broken && pc.set(profile)
        }
        val quiet = DesktopQuiet(shaky, file)
        quiet.sync(false); Thread.sleep(200)
        assertTrue(file.exists())
        broken = false
        quiet.sync(false); quiet.close()
        assertEquals(QuietHours.OFF, pc.profile); assertFalse(file.exists())
    }

    @Test fun `depois de uma queda, a proxima abertura devolve o som`() {
        val pc = Fake(QuietHours.PRIORITY); val file = marker().apply { writeText("") }
        DesktopQuiet(pc, file).apply { sync(false) }.close()
        assertEquals(QuietHours.OFF, pc.profile)
    }

    @Test fun `o Windows de verdade obedece`() {
        assumeTrue(System.getProperty("os.name") in setOf("Windows 10", "Windows 11"))
        assertTrue(DesktopQuiet(WindowsQuietHours, marker()).works)
        WindowsQuietHours.set(QuietHours.OFF)
        // Várias vezes seguidas, sem pausa: é o que acontece ao pausar e continuar depressa.
        repeat(5) { turn ->
            val file = marker(); val quiet = DesktopQuiet(WindowsQuietHours, file)
            quiet.sync(true)
            val took = waitFor(QuietHours.PRIORITY)
            assertEquals(QuietHours.PRIORITY, WindowsQuietHours.get(), "ligar, vez $turn, ${took} ms, marca ${file.exists()}")
            quiet.close()
            assertEquals(QuietHours.OFF, WindowsQuietHours.get(), "desligar, vez $turn")
            println("vez $turn: ligou em $took ms")
        }
        // Liga e desliga sem esperar nada: no fim o som tem de estar de volta.
        DesktopQuiet(WindowsQuietHours, marker()).apply { sync(true); sync(false) }.close()
        Thread.sleep(1500)
        assertEquals(QuietHours.OFF, WindowsQuietHours.get(), "ligar e desligar na hora")
    }

    private fun waitFor(profile: String): Long {
        val start = System.nanoTime()
        fun ms() = (System.nanoTime() - start) / 1_000_000
        while (WindowsQuietHours.get() != profile && ms() < 10_000) Thread.sleep(50)
        return ms()
    }
}
