import app.pessoal.rotina.ui.QuietControl
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.Guid.GUID
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/** O perfil de Não Perturbe em vigor no computador. */
interface QuietHours {
    fun get(): String?
    fun set(profile: String): Boolean

    companion object {
        const val OFF = "Microsoft.QuietHoursProfile.Unrestricted"
        const val PRIORITY = "Microsoft.QuietHoursProfile.PriorityOnly"
    }
}

/**
 * O Windows não oferece uma forma oficial de um app ligar o Não Perturbe. Esta é a peça que a própria
 * tela de Configurações usa; o teste do CI confere a cada versão se ela continua respondendo.
 * Se um dia mudar, o Prumo só deixa de silenciar.
 */
object WindowsQuietHours : QuietHours {
    private val CLASS = GUID("{f53321fa-34f8-4b7f-b9a3-361877cb94cf}")
    private val INTERFACE = GUID("{6bff4732-81ec-4ffb-ae67-b6c1bc29631f}")

    private fun <T> use(block: (Pointer) -> T): T? = runCatching {
        Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED)
        val found = PointerByReference()
        if (Ole32.INSTANCE.CoCreateInstance(CLASS, null, WTypes.CLSCTX_LOCAL_SERVER or WTypes.CLSCTX_INPROC_SERVER, INTERFACE, found).toInt() != 0) return null
        try { block(found.value) } finally { call(found.value, 2) }
    }.getOrNull()

    /** Chama a função de número [index] da tabela do objeto. 2 = soltar, 3 = ler o perfil, 4 = trocar. */
    private fun call(self: Pointer, index: Int, vararg args: Any): Int =
        Function.getFunction(self.getPointer(0).getPointer(index * com.sun.jna.Native.POINTER_SIZE.toLong()), Function.ALT_CONVENTION)
            .invokeInt(arrayOf(self, *args))

    override fun get(): String? = use { self ->
        val text = PointerByReference()
        if (call(self, 3, text) != 0) null else text.value?.let { p -> p.getWideString(0).also { Ole32.INSTANCE.CoTaskMemFree(p) } }
    }

    /**
     * O Windows responde "ok" na hora, mas só aplica entre 30 ms e 2 s depois, e desfaz um pedido que chegue nesse meio.
     * Por isso só termina quando a troca valeu de verdade, e pede de novo se ela for desfeita.
     */
    override fun set(profile: String): Boolean {
        repeat(4) {
            if (use { self -> call(self, 4, WString(profile)) == 0 } == true && settled(profile)) return true
            Thread.sleep(250)
        }
        return get() == profile
    }

    private fun settled(profile: String): Boolean {
        fun right() = get() == profile && (silenced() ?: (profile != QuietHours.OFF)) == (profile != QuietHours.OFF)
        val limit = System.nanoTime() + 3_000_000_000
        while (System.nanoTime() < limit) {
            if (right()) { Thread.sleep(150); if (right()) return true }
            Thread.sleep(30)
        }
        return false
    }

    /** O estado em vigor, não o último pedido. null se esta versão do Windows não contar. */
    private fun silenced(): Boolean? = runCatching {
        val value = Memory(4)
        val failed = Function.getFunction("ntdll", "NtQueryWnfStateData")
            .invokeInt(arrayOf(LongByReference(0x0D83063EA3BF1C75), null, null, IntByReference(), value, IntByReference(4)))
        if (failed != 0) null else value.getInt(0) != 0
    }.getOrNull()
}

/** Liga o Não Perturbe com o timer e devolve como estava. [marker] lembra, mesmo se o computador cair, que fomos nós que ligamos. */
class DesktopQuiet(private val hours: QuietHours, private val marker: File) : QuietControl {
    private val line = Executors.newSingleThreadExecutor { Thread(it, "silencio").apply { isDaemon = true } }

    override val allowed = true
    override val picksPeople = false
    override fun ask() = Unit
    override fun openSystem() { try { Desktop.getDesktop().browse(URI("ms-settings:notifications")) } catch (_: Exception) {} }

    /** Falso se esta versão do Windows não tiver mais a peça: aí a opção nem aparece. */
    val works: Boolean by lazy { runCatching { line.submit<Boolean> { hours.get() != null }.get(3, TimeUnit.SECONDS) }.getOrDefault(false) }

    fun sync(want: Boolean) = run { if (want) begin() else end() }

    /** Na saída, a fila já fechou: o que chegar depois não vale mais. */
    private fun run(job: () -> Unit) { try { line.execute(job) } catch (_: RejectedExecutionException) {} }

    private fun begin() {
        // Já ligamos, ou a pessoa já estava em Não Perturbe por conta própria: não há o que mexer.
        if (marker.exists() || hours.get() != QuietHours.OFF) return
        marker.writeText("")
        if (!hours.set(QuietHours.PRIORITY)) Files.deleteIfExists(marker.toPath())
    }

    private fun end() {
        if (!marker.exists()) return
        // Sem resposta do Windows, a marca fica: a próxima atualização tenta de novo, para nunca sobrar silêncio.
        val now = hours.get() ?: return
        if (now == QuietHours.PRIORITY && !hours.set(QuietHours.OFF)) return
        Files.deleteIfExists(marker.toPath())
    }

    /** O Windows esconderia também o aviso do Prumo: abre uma brecha só para ele aparecer. */
    fun letThrough(show: () -> Unit) {
        run {
            val ours = marker.exists() && hours.get() == QuietHours.PRIORITY
            if (ours) { hours.set(QuietHours.OFF); Thread.sleep(700) }
            show()
            if (ours) { Thread.sleep(1500); hours.set(QuietHours.PRIORITY) }
        }
    }

    /** Ao sair do Prumo não sobra ninguém para devolver o som. */
    fun close() {
        sync(false)
        line.shutdown()
        line.awaitTermination(8, TimeUnit.SECONDS)
    }
}
