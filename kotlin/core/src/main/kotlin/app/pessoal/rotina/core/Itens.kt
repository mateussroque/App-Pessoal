@file:UseSerializers(UuidSerializer::class)

package app.pessoal.rotina.core

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Uma parte de uma tarefa: um item da compra, um passo do relatório. */
@Serializable
data class TaskItem(val id: UUID = UUID.randomUUID(), val text: String, val done: Boolean = false)

/** "2 de 5"; null sem itens. */
val WorkTask.itemsText: String? get() = items?.let { l -> "${l.count { it.done }} de ${l.size}" }

/** Como fica ao salvar: sem itens em branco. */
val WorkTask.tidy: WorkTask get() = copy(title = title.trim(), items = items.orEmpty().map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }.ifEmpty { null })

/** Marcar tudo não conclui a tarefa: pode faltar entregar. */
fun WorkTask.setItem(id: UUID, done: Boolean) = copy(items = items?.map { if (it.id == id) it.copy(done = done) else it })

fun AppData.setItem(id: UUID, task: UUID, done: Boolean) = copy(tasks = tasks.map { if (it.id == task) it.setItem(id, done) else it })

/** "Mercado: leite, pão e ovos" → Mercado, com três itens. Sem vírgula é só um título com dois-pontos. */
internal fun splitItems(title: String): Pair<String, List<String>>? {
    val colon = title.indexOf(": ")
    val name = title.take(maxOf(colon, 0)).trim()
    if (name.isEmpty()) return null
    val parts = title.drop(colon + 2).split(",").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size < 2) return null
    val last = parts.last()
    val and = last.lastIndexOf(" e ")
    val end = if (and >= 0) listOf(last.take(and), last.drop(and + 3)) else listOf(last.removePrefix("e "))
    val items = (parts.dropLast(1) + end).map { it.trim() }.filter { it.isNotEmpty() }.map { it.replaceFirstChar(Char::uppercase) }
    return if (items.size > 1) name to items else null
}
