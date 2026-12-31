package app.pessoal.rotina

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.ui.SyncFolder
import app.pessoal.rotina.ui.isSyncFile

/** A pasta que a pessoa escolheu na tela de arquivos do Android. */
class TreeFolder(context: Context, path: String) : SyncFolder {
    private val resolver = context.contentResolver
    private val tree = Uri.parse(path)

    private fun children(parent: String): Map<String, String> = buildMap {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        checkNotNull(resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID), null, null, null)) { "a pasta não abriu" }
            .use { while (it.moveToNext()) put(it.getString(0), it.getString(1)) }
    }

    private fun document(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    /** A pasta Prumo: a própria escolhida ou uma dentro dela, como nos outros aparelhos. */
    private val dir: String by lazy {
        val root = DocumentsContract.getTreeDocumentId(tree)
        val name = resolver.query(document(root), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        if (name == APP_NAME) root else children(root)[APP_NAME]
            ?: DocumentsContract.getDocumentId(checkNotNull(DocumentsContract.createDocument(resolver, document(root), Document.MIME_TYPE_DIR, APP_NAME)) { "não deu para criar a pasta" })
    }

    override fun read(): Map<String, String> = children(dir).filterKeys(::isSyncFile).mapValues { (_, id) ->
        checkNotNull(resolver.openInputStream(document(id))) { "um arquivo não abriu" }.use { it.readBytes().decodeToString() }
    }

    override fun write(name: String, text: String) {
        val uri = children(dir)[name]?.let(::document)
            ?: checkNotNull(DocumentsContract.createDocument(resolver, document(dir), "application/json", name)) { "não deu para criar o arquivo" }
        checkNotNull(resolver.openOutputStream(uri, "wt")) { "não deu para gravar" }.use { it.write(text.toByteArray()) }
    }

    override fun delete(name: String) { children(dir)[name]?.let { DocumentsContract.deleteDocument(resolver, document(it)) } }
}
