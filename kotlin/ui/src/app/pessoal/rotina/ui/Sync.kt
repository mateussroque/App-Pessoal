package app.pessoal.rotina.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.SyncFile
import app.pessoal.rotina.core.SyncState
import app.pessoal.rotina.core.folderRoutine
import app.pessoal.rotina.core.join
import app.pessoal.rotina.core.mark
import app.pessoal.rotina.core.markAll
import app.pessoal.rotina.core.origin
import app.pessoal.rotina.core.prune
import app.pessoal.rotina.core.settle
import app.pessoal.rotina.core.syncFileFromJson
import app.pessoal.rotina.core.syncStateFromJson
import app.pessoal.rotina.core.toJson
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A pasta que os aparelhos dividem. Tudo aqui pode demorar ou falhar: a nuvem é de outra pessoa. */
interface SyncFolder {
    /** Os arquivos do Prumo: nome → conteúdo. */
    fun read(): Map<String, String>
    fun write(name: String, text: String)
    fun delete(name: String)
}

fun isSyncFile(name: String) = name.startsWith("prumo-") && name.endsWith(".json") && name != "prumo-backup.json"

/** Uma pasta comum, que o iCloud, o OneDrive ou o Google Drive leva para os outros aparelhos. */
class DiskFolder(path: String) : SyncFolder {
    private val dir = File(path).let { if (it.name == APP_NAME) it else File(it, APP_NAME) }

    override fun read(): Map<String, String> {
        // Criar só dentro de algo que existe: um pendrive tirado não pode virar uma pasta nova no disco.
        if (!dir.isDirectory) { check(dir.parentFile?.isDirectory == true) { "A pasta não está mais lá." }; Files.createDirectories(dir.toPath()) }
        return checkNotNull(dir.listFiles()) { "A pasta não abriu." }.filter { isSyncFile(it.name) }.associate { it.name to it.readText() }
    }

    override fun write(name: String, text: String) {
        // Grava ao lado e troca: a nuvem nunca vê um arquivo pela metade.
        val temp = File(dir, "$name.novo").apply { writeText(text) }
        Files.move(temp.toPath(), File(dir, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    override fun delete(name: String) { Files.deleteIfExists(File(dir, name).toPath()) }
}

/**
 * Mantém este aparelho igual aos outros por uma pasta da pessoa. Sem servidor e sem conta do Prumo.
 * Cada aparelho grava um arquivo só seu e lê os dos outros. Só na thread principal, menos a leitura e a gravação.
 */
class Sync(private val file: File, private val store: Store, private val name: String, private val io: CoroutineContext = Dispatchers.IO, private val open: (String) -> SyncFolder) {
    private var state by mutableStateOf(runCatching { syncStateFromJson(file.readText()) }.getOrNull())
    val isOn get() = state != null
    /** Última vez que deu certo. */
    var last by mutableStateOf<Instant?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    /** Os outros aparelhos vistos na pasta. */
    var others by mutableStateOf(emptyList<String>())
        private set

    private val lock = Mutex()
    private val changed = Channel<Unit>(Channel.CONFLATED)
    /** Dados que acabaram de chegar: não são mudança deste aparelho. */
    private var incoming: AppData? = null
    /** A última gravação do estado falhou: tenta de novo na próxima vez. */
    private var unsaved = false

    init {
        store.onChange = { old, new, now ->
            state?.let { s ->
                val marks = mark(incoming ?: old, new, s.marks, s.device, now)
                if (marks != s.marks) { keep(s.copy(marks = marks)); if (incoming == null) changed.trySend(Unit) }
            }
        }
        state?.let {
            // Os dados se perderam e as marcas não: com elas, os outros achariam que tudo foi apagado. Sem elas, a pasta devolve tudo.
            val lost = "pronto" in it.marks && !store.data.onboarded
            keep(it.copy(marks = if (lost) emptyMap() else prune(it.marks, store.today, store.clock)))
        }
    }

    /** Fica de olho: logo depois de uma mudança aqui e, sem mudança, de minuto em minuto. */
    suspend fun watch() {
        while (true) {
            if (isOn) sync()
            withTimeoutOrNull(60_000) { changed.receive(); delay(1_500) }
        }
    }

    fun soon() { changed.trySend(Unit) }

    /** O que já existe na pasta escolhida. null = não abriu. */
    suspend fun look(folder: String): List<SyncFile>? = runCatching { withContext(io) { open(folder).read() } }
        .onFailure { problem = "Não consegui abrir essa pasta: ${it.message}" }.getOrNull()?.also { problem = null }?.values?.mapNotNull(::parse)

    /** Começa a sincronizar. [keep]: junta a rotina daqui com a da pasta, em vez de trocar. */
    suspend fun start(folder: String, found: List<SyncFile>, keep: Boolean) {
        val now = store.time()
        val device = UUID.randomUUID().toString().take(8).uppercase()
        val me = SyncFile(device, name, store.data)
        val routine = folderRoutine(found)
        if (routine == null) keep(SyncState(device, folder, markAll(store.data, device, now)))
        else {
            try { copy() } catch (e: Exception) { problem = "Não comecei, porque não consegui guardar uma cópia da sua rotina: ${e.message}"; return }
            receive(join(me, routine, keep, now), folder)
        }
        sync()
    }

    suspend fun stop() = lock.withLock {
        val s = state ?: return@withLock
        state = null
        withContext(io) { Files.deleteIfExists(file.toPath()); runCatching { open(s.folder).delete(mine(s)) } }
        last = null; problem = null; others = emptyList()
    }

    suspend fun sync() = lock.withLock {
        val s = state ?: return@withLock
        try {
            val folder = open(s.folder)
            val files = withContext(io) { folder.read() }
            val read = withContext(io) { files.mapNotNull { (name, text) -> parse(text)?.let { name to it } } }
            // A pessoa pode ter mexido no app durante a leitura: junta com o que há agora.
            val now = state ?: return@withLock
            val me = SyncFile(now.device, name, store.data, now.marks)
            val both = settle(me, read.map { it.second }, store.time())
            // Os dois começaram sem se ver, e este aparelho vai se juntar ao outro.
            if (me.origin != null && both.origin != me.origin) copy()
            if (both.data != store.data || both.marks != now.marks) receive(both, now.folder)
            val out = SyncFile(now.device, name, store.data.copy(session = null, quiet = emptyMap()), state!!.marks).toJson()
            if (files[mine(s)] != out) withContext(io) { folder.write(mine(s), out) }
            others = read.filter { it.first != mine(now) }.map { it.second.name }.distinct()
            if (unsaved) keep(state!!)
            last = store.time()
            if (!unsaved) problem = null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            problem = "Não consegui sincronizar: ${e.message ?: "a pasta não abriu"}"
        }
    }

    private fun receive(new: SyncFile, folder: String) {
        keep(SyncState(new.device, folder, new.marks))
        incoming = new.data
        try { store.apply { _, _ -> new.data } } finally { incoming = null }
    }

    /** Por garantia, uma cópia do que havia aqui antes de juntar com outra rotina. */
    private fun copy() = File(file.parentFile, "rotina-antes-de-sincronizar.json").writeText(store.data.toJson())

    private fun mine(s: SyncState) = "prumo-${s.device}.json"
    private fun parse(text: String) = runCatching { syncFileFromJson(text) }.getOrNull()

    private fun keep(new: SyncState) {
        state = new
        unsaved = try {
            val temp = File(file.path + ".novo")
            temp.writeText(new.toJson())
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            false
        } catch (e: Exception) {
            problem = "Não consegui guardar a sincronização: ${e.message}"
            true
        }
    }
}
