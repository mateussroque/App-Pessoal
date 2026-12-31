package app.pessoal.rotina

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Um app de arquivos como os da loja, por cima de uma pasta comum. O id do documento é o caminho. */
class FilesProvider : DocumentsProvider() {
    override fun onCreate() = true
    override fun queryRoots(projection: Array<String>?): Cursor = MatrixCursor(arrayOf())
    override fun queryDocument(id: String, projection: Array<String>?): Cursor = rows(projection, listOf(File(id)))
    override fun queryChildDocuments(parent: String, projection: Array<String>?, order: String?): Cursor = rows(projection, File(parent).listFiles()!!.toList())
    override fun isChildDocument(parent: String, id: String) = id.startsWith(parent)
    override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor = ParcelFileDescriptor.open(File(id), ParcelFileDescriptor.parseMode(mode))
    override fun deleteDocument(id: String) = Files.delete(File(id).toPath())
    override fun createDocument(parent: String, mime: String, name: String): String =
        File(parent, name).also { if (mime == Document.MIME_TYPE_DIR) Files.createDirectory(it.toPath()) else it.writeText("") }.path

    private fun rows(columns: Array<String>?, files: List<File>) = MatrixCursor(columns).apply {
        files.forEach { f -> addRow(columns!!.map { if (it == Document.COLUMN_DISPLAY_NAME) f.name else f.path }) }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TreeFolderTest {
    private val root: File = Files.createTempDirectory("nuvem").toFile()

    private fun folder(at: File): TreeFolder {
        Robolectric.buildContentProvider(FilesProvider::class.java).create(ProviderInfo().apply {
            authority = "teste.arquivos"; exported = true; grantUriPermissions = true
            readPermission = "android.permission.MANAGE_DOCUMENTS"; writePermission = readPermission
        })
        return TreeFolder(RuntimeEnvironment.getApplication(), DocumentsContract.buildTreeDocumentUri("teste.arquivos", at.path).toString())
    }

    @Test fun `grava por cima e apaga sem tocar no que tem outro dono`() {
        File(root, "outra coisa.txt").writeText("não é nosso")
        assertEquals(emptyMap<String, String>(), folder(root).read())
        folder(root).write("prumo-A.json", "um texto comprido, com acentuação")
        folder(root).write("prumo-A.json", "curto")
        File(root, "Prumo/prumo-backup.json").writeText("backup")
        assertEquals(mapOf("prumo-A.json" to "curto"), folder(root).read())
        // Quem escolhe a própria pasta Prumo chega ao mesmo lugar.
        assertEquals(mapOf("prumo-A.json" to "curto"), folder(File(root, "Prumo")).read())
        folder(root).delete("prumo-A.json")
        assertEquals(emptyMap<String, String>(), folder(root).read())
        assertTrue(File(root, "outra coisa.txt").exists() && File(root, "Prumo/prumo-backup.json").exists())
    }
}
