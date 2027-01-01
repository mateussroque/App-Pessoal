import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pessoal.rotina.ui.Switch
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Ctrl + Alt + P em qualquer programa do Windows. Só se a pessoa ligar: a tecla deixa de chegar aos outros programas.
 * [pressed] roda fora da linha da tela. O arquivo só existe quando está ligada.
 */
class GlobalKey(private val saved: File, private val pressed: () -> Unit) : Switch {
    override var on by mutableStateOf(false)
        private set
    private var loop = 0
    private var waiting: Thread? = null

    init { if (saved.exists()) register() }

    override fun turn(on: Boolean) {
        if (on == this.on) return
        if (on) register() else release()
        runCatching { if (this.on) saved.createNewFile() else saved.delete() }
    }

    /** O Windows entrega a tecla à mesma linha de execução que a pediu, por isso ela fica esperando. */
    private fun register() {
        val answered = CountDownLatch(1)
        var ok = false
        waiting = thread(isDaemon = true, name = "tecla-global") {
            val user = User32.INSTANCE
            loop = Kernel32.INSTANCE.GetCurrentThreadId()
            ok = user.RegisterHotKey(null, ID, WinUser.MOD_CONTROL or WinUser.MOD_ALT or WinUser.MOD_NOREPEAT, KEY_P)
            answered.countDown()
            if (!ok) return@thread
            val msg = WinUser.MSG()
            while (user.GetMessage(msg, null, 0, 0) > 0) if (msg.message == WinUser.WM_HOTKEY) pressed()
            user.UnregisterHotKey(null, ID)
        }
        answered.await(2, TimeUnit.SECONDS)
        on = ok // falso quando outro programa já usa a mesma tecla
    }

    private fun release() {
        User32.INSTANCE.PostThreadMessage(loop, WinUser.WM_QUIT, WinDef.WPARAM(0), WinDef.LPARAM(0))
        waiting?.join(2_000) // ligar de novo logo em seguida precisa da tecla já solta
        on = false
    }

    private companion object {
        const val ID = 1
        const val KEY_P = 0x50
    }
}
