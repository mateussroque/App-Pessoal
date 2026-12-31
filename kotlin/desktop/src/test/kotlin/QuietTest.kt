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

    @Test fun `depois de uma queda, a proxima abertura devolve o som`() {
        val pc = Fake(QuietHours.PRIORITY); val file = marker().apply { writeText("") }
        DesktopQuiet(pc, file).apply { sync(false) }.close()
        assertEquals(QuietHours.OFF, pc.profile)
    }

    @Test fun `o Windows de verdade obedece`() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        assertTrue(DesktopQuiet(WindowsQuietHours, marker()).works)
        WindowsQuietHours.set(QuietHours.OFF)
        assertEquals(QuietHours.OFF, WindowsQuietHours.get())
        val quiet = DesktopQuiet(WindowsQuietHours, marker())
        quiet.sync(true)
        Thread.sleep(1500)
        val during = WindowsQuietHours.get()
        quiet.close()
        assertEquals(QuietHours.PRIORITY, during)
        assertEquals(QuietHours.OFF, WindowsQuietHours.get())
    }
}
