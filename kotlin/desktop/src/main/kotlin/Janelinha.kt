import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.ui.MiniTimer
import app.pessoal.rotina.ui.PrumoTheme
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.Switch
import java.awt.MouseInfo
import java.awt.Point
import java.io.File

/** Ligada até a pessoa desligar: o arquivo só existe quando ela não quer. */
class FileSwitch(private val off: File) : Switch {
    override var on by mutableStateOf(!off.exists())
        private set

    override fun turn(on: Boolean) {
        runCatching { if (on) off.delete() else off.createNewFile() }
        this.on = !off.exists()
    }
}

/** O papel da Ilha no computador. Não recebe o teclado: aparecer não interrompe o que a pessoa está digitando. */
@Composable
fun MiniWindow(store: Store, state: WindowState, onOpen: () -> Unit) {
    Window({}, state, title = "$APP_NAME: timer", undecorated = true, transparent = true, resizable = false, focusable = false, alwaysOnTop = true) {
        val drag = Modifier.pointerInput(Unit) {
            // Pela posição do mouse na tela: dentro da janela ela mudaria junto com o arrasto.
            var grip = Point()
            fun mouse() = MouseInfo.getPointerInfo()?.location
            detectDragGestures({ mouse()?.let { m -> grip = Point(m.x - window.x, m.y - window.y) } }) { change, _ ->
                change.consume()
                mouse()?.let { m -> window.setLocation(m.x - grip.x, m.y - grip.y) }
            }
        }
        PrumoTheme(desktopFonts) { MiniTimer(store, drag, onOpen) }
    }
}
