import app.pessoal.rotina.core.*
import app.pessoal.rotina.ui.DiskFolder
import app.pessoal.rotina.ui.Effects
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.Sync
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/** Dois aparelhos de verdade, cada um com os seus arquivos, e uma pasta no meio. */
class SyncTest {
    private object Silent : Effects {
        override fun deliver(data: AppData, clock: DayClock, now: Instant) = Unit
        override fun sync(data: AppData, clock: DayClock, now: Instant) = Unit
    }

    private class Device(val name: String, data: AppData?) {
        val home: File = Files.createTempDirectory(name).toFile()
        var store = open()
        var sync = connect()
        init { if (data != null) store.apply { _, _ -> data } }
        fun open() = Store(File(home, "rotina.json"), Silent)
        fun connect() = Sync(File(home, "sincronia.json"), store, name) { DiskFolder(it) }
        /** Fecha e abre o app. */
        fun restart() { store = open(); sync = connect() }
        val titles get() = store.data.blocks.map { it.title }.sorted()
    }

    private fun block(title: String) = RoutineBlock(title = title, category = Category.TRABALHO, startMinute = 540, durationMinutes = 60)
    private val cloud: File = Files.createTempDirectory("nuvem").toFile()

    @Test fun `dois aparelhos pela mesma pasta`() = runBlocking {
        val phone = Device("iPhone", AppData(onboarded = true, blocks = listOf(block("Trabalho"))))
        assertEquals(emptyList(), phone.sync.look(cloud.path))
        phone.sync.start(cloud.path, emptyList(), keep = false)
        phone.store.water(250)

        val pc = Device("PC", null)
        phone.sync.sync()
        val found = assertNotNull(pc.sync.look(cloud.path))
        assertEquals(listOf("iPhone"), found.map { it.name })
        pc.sync.start(cloud.path, found, keep = false)
        assertEquals(listOf("Trabalho"), pc.titles)
        assertEquals(250, pc.store.data.log(pc.store.today).waterMl)

        // Sem abrir a pasta por um tempo, fechando o app no meio.
        pc.store.water(300)
        pc.store.apply { _, _ -> copy(blocks = blocks + block("Yoga")) }
        pc.restart()
        phone.store.water(200)
        pc.sync.sync(); phone.sync.sync(); pc.sync.sync()
        assertEquals(750, phone.store.data.log(phone.store.today).waterMl)
        assertEquals(phone.titles, pc.titles)
        assertEquals(phone.store.data.days, pc.store.data.days)
        assertEquals(listOf("PC"), phone.sync.others)

        // Tudo igual: a nuvem não recebe arquivo novo à toa.
        fun written() = File(cloud, "Prumo").listFiles()!!.associate { it.name to it.lastModified() }
        val before = written()
        assertEquals(2, before.size)
        Thread.sleep(20)
        repeat(3) { phone.sync.sync(); pc.sync.sync() }
        assertEquals(before, written())

        pc.sync.stop()
        assertFalse(pc.sync.isOn)
        assertEquals(1, written().size)
        pc.store.water(100)
        phone.sync.sync()
        assertEquals(750, phone.store.data.log(phone.store.today).waterMl)
    }

    @Test fun `pasta que sumiu avisa e volta sozinha`() = runBlocking {
        val pc = Device("PC", AppData(onboarded = true, blocks = listOf(block("Trabalho"))))
        pc.sync.start(cloud.path, emptyList(), keep = false)
        val away = File(cloud.parentFile, cloud.name + "-fora")
        Files.move(cloud.toPath(), away.toPath())
        pc.store.water(250)
        pc.sync.sync()
        assertNotNull(pc.sync.problem)
        assertFalse(cloud.exists())
        assertEquals(listOf("Trabalho"), pc.titles)
        Files.move(away.toPath(), cloud.toPath())
        File(cloud, "Prumo/prumo-ESTRAGADO.json").writeText("{ pela metade")
        pc.sync.sync()
        assertNull(pc.sync.problem)
        val mine = File(cloud, "Prumo").listFiles()!!.first { "ESTRAGADO" !in it.name }
        assertEquals(250, syncFileFromJson(mine.readText()).data.log(pc.store.today).waterMl)
    }

    @Test fun `a nuvem demorou e cada um entrou sozinho`() = runBlocking {
        val phone = Device("iPhone", AppData(onboarded = true, blocks = listOf(block("Trabalho"))))
        phone.sync.start(cloud.path, emptyList(), keep = false)
        Thread.sleep(5)
        val pc = Device("PC", AppData(onboarded = true, blocks = listOf(block("Violão"), block("trabalho"))))
        pc.sync.start(cloud.path, emptyList(), keep = false)
        phone.sync.sync(); pc.sync.sync()
        assertEquals(listOf("Trabalho", "Violão"), phone.titles)
        assertEquals(listOf("Trabalho", "Violão"), pc.titles)
        assertEquals(listOf("Violão", "trabalho"), appDataFromJson(File(pc.home, "rotina-antes-de-sincronizar.json").readText()).blocks.map { it.title })
    }

    @Test fun `perder os dados nada apaga nos outros e a pasta devolve`() = runBlocking {
        val phone = Device("iPhone", AppData(onboarded = true, blocks = listOf(block("Trabalho"))))
        phone.sync.start(cloud.path, emptyList(), keep = false)
        val pc = Device("PC", null)
        pc.sync.start(cloud.path, pc.sync.look(cloud.path)!!, keep = false)
        pc.store.water(250); pc.sync.sync()
        File(pc.home, "rotina.json").writeText("{ pela metade")
        pc.restart()
        assertEquals(emptyList(), pc.titles)
        pc.sync.sync(); phone.sync.sync()
        assertEquals(listOf("Trabalho"), pc.titles)
        assertEquals(listOf("Trabalho"), phone.titles)
        assertEquals(listOf(250, 250), listOf(pc, phone).map { it.store.data.log(it.store.today).waterMl })
    }

    @Test fun `sem conseguir gravar o estado avisa e tenta de novo`() = runBlocking {
        val pc = Device("PC", AppData(onboarded = true, blocks = listOf(block("Trabalho"))))
        pc.sync.start(cloud.path, emptyList(), keep = false)
        val blocker = File(pc.home, "sincronia.json.novo").apply { mkdir() } // no lugar do arquivo temporário
        pc.store.water(250)
        assertNotNull(pc.sync.problem)
        pc.sync.sync()
        assertNotNull(pc.sync.problem)
        Files.delete(blocker.toPath())
        pc.sync.sync()
        assertNull(pc.sync.problem)
        pc.restart()
        pc.sync.sync()
        assertEquals(250, pc.store.data.log(pc.store.today).waterMl)
    }

    @Test fun `juntar as duas rotinas`() = runBlocking {
        val phone = Device("iPhone", AppData(onboarded = true, blocks = listOf(block("Trabalho"))))
        phone.sync.start(cloud.path, emptyList(), keep = false)
        val pc = Device("PC", AppData(onboarded = true, blocks = listOf(block("Violão"), block("trabalho"))))
        pc.sync.start(cloud.path, pc.sync.look(cloud.path)!!, keep = true)
        phone.sync.sync()
        assertEquals(listOf("Trabalho", "Violão"), phone.titles)
        assertEquals(listOf("Trabalho", "Violão"), pc.titles)
    }
}
