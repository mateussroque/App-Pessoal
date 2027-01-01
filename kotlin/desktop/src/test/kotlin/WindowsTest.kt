import androidx.compose.ui.input.key.Key
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.log
import app.pessoal.rotina.ui.Cover
import app.pessoal.rotina.ui.Effects
import app.pessoal.rotina.ui.Router
import app.pessoal.rotina.ui.SessionAction
import app.pessoal.rotina.ui.Sheet
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.Tab
import app.pessoal.rotina.ui.demoDay
import java.awt.Robot
import java.awt.event.KeyEvent
import java.io.File
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

class WindowsTest {
    private object Silent : Effects {
        override fun deliver(data: AppData, clock: DayClock, now: Instant) = Unit
        override fun sync(data: AppData, clock: DayClock, now: Instant) = Unit
    }

    private fun store() = Store(File.createTempFile("prumo", ".json").apply { delete() }, Silent)

    @Test fun `atalhos do teclado`() {
        val store = store(); val router = Router()
        assertFalse(shortcut(Key.N, store, router), "antes de montar a rotina, nada")
        store.apply { now, clock -> demoDay(now, clock) }
        assertTrue(shortcut(Key.Three, store, router)); assertEquals(Tab.ROUTINE, router.tab)
        assertTrue(shortcut(Key.N, store, router)); assertEquals(Sheet.NewTask, router.sheet)
        val before = store.data.log(store.today).waterMl
        assertTrue(shortcut(Key.B, store, router)); assertEquals(before + store.data.settings.cupMl, store.data.log(store.today).waterMl)
        assertFalse(shortcut(Key.Spacebar, store, router), "sem timer, o espaço não faz nada")
        assertTrue(shortcut(Key.T, store, router)); assertEquals(Sheet.FocusSetup(), router.sheet)
        store.start(store.data.blocks.first { it.category.hasTimer })
        assertTrue(shortcut(Key.Spacebar, store, router)); assertTrue(store.data.session!!.isPaused)
        assertTrue(shortcut(Key.T, store, router)); assertEquals(Cover.Focus, router.cover)
        router.editing = true
        assertFalse(shortcut(Key.One, store, router), "não joga fora o que está sendo editado")
        store.session(SessionAction.FINISH)
    }

    @Test fun `a janelinha do timer fica ligada ate a pessoa desligar`() {
        val file = File.createTempFile("prumo", "").apply { delete() }
        val mini = FileSwitch(file)
        assertTrue(mini.on)
        mini.turn(false)
        assertFalse(mini.on); assertFalse(FileSwitch(file).on, "continua desligada ao abrir de novo")
        mini.turn(true)
        assertTrue(FileSwitch(file).on)
    }

    @Test fun `a tecla global no Windows de verdade`() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val file = File.createTempFile("prumo", "").apply { delete() }
        val pressed = CountDownLatch(1)
        val key = GlobalKey(file) { pressed.countDown() }
        assertFalse(key.on, "vem desligada")
        key.turn(true)
        try {
            assertTrue(key.on); assertTrue(file.exists())
            assertFalse(GlobalKey(file) {}.on, "a mesma tecla não pode ter dois donos")
            val keys = listOf(KeyEvent.VK_CONTROL, KeyEvent.VK_ALT, KeyEvent.VK_P)
            Robot().apply { keys.forEach(::keyPress); keys.reversed().forEach(::keyRelease) }
            assertTrue(pressed.await(10, TimeUnit.SECONDS), "a tecla deveria chegar ao Prumo")
        } finally { key.turn(false) }
        assertFalse(key.on); assertFalse(file.exists())
    }

    @Test fun `abrir com o Windows de verdade`() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val startup = WindowsStartup("C:\\Pasta com espaço\\Prumo.exe", "PrumoTeste")
        try {
            startup.turn(true)
            assertTrue(startup.on, "${startup.failure}")
            val saved = com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER,
                "Software\\Microsoft\\Windows\\CurrentVersion\\Run", "PrumoTeste")
            assertEquals("\"C:\\Pasta com espaço\\Prumo.exe\" --recolhido", saved)
        } finally { startup.turn(false) }
        assertFalse(startup.on)
    }
}
