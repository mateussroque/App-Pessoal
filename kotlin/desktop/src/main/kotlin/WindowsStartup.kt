import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.ui.Switch
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER

/** Abre com o Windows, só para esta pessoa e só se ela ligar. É a mesma lista de Configurações › Aplicativos › Inicialização. */
class WindowsStartup(private val app: String, private val name: String = APP_NAME) : Switch {
    override var on by mutableStateOf(read())
        private set
    internal var failure: Throwable? = null
        private set

    override fun turn(on: Boolean) {
        failure = runCatching {
            if (on) {
                Advapi32Util.registryCreateKey(HKEY_CURRENT_USER, RUN) // num usuário novo do Windows a lista ainda não existe
                Advapi32Util.registrySetStringValue(HKEY_CURRENT_USER, RUN, name, "\"$app\" $HIDDEN")
            } else if (read()) Advapi32Util.registryDeleteValue(HKEY_CURRENT_USER, RUN, name)
        }.exceptionOrNull()
        this.on = read() // o que o Windows guardou, não o que foi pedido
    }

    private fun read() = runCatching { Advapi32Util.registryValueExists(HKEY_CURRENT_USER, RUN, name) }.getOrDefault(false)

    companion object {
        /** Aberto pelo Windows: começa recolhido. */
        const val HIDDEN = "--recolhido"
        private const val RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    }
}
