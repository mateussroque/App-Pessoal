package app.pessoal.rotina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.allActivities
import app.pessoal.rotina.core.deleteActivity
import app.pessoal.rotina.core.saveActivity

/** Mostra a atividade escolhida; um toque abre a lista. */
@Composable
fun ActivityCell(selected: Category, onlyTimed: Boolean = false, onPick: (Category) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Cell(onClick = { open = true }, clickLabel = "Mudar atividade") {
        CategoryIcon(selected)
        Texts(selected.label, "Atividade")
        Icon(Icons.More, null, tint = colors.onSurfaceVariant)
    }
    if (open) ActivitiesDialog(selected, onlyTimed, onPick) { open = false }
}

/** Lista de atividades. Com [selected], escolhe a do bloco; sem, só organiza as criadas. */
@Composable
fun ActivitiesDialog(selected: Category?, onlyTimed: Boolean = false, onPick: (Category) -> Unit = {}, onDismiss: () -> Unit) {
    val store = LocalStore.current
    var editing by remember { mutableStateOf<Category?>(null) }
    val list = (if (selected == null) store.data.activities else store.data.allActivities).filter { !onlyTimed || it.hasTimer }
    Panel(if (selected == null) "Minhas atividades" else "Atividade", onDismiss, { TextButton(onDismiss) { Text("Fechar") } }) {
        Section(footer = if (selected == null && list.isEmpty()) "Crie o que falta no seu dia, com nome, ícone e cor." else null) {
            list.forEachIndexed { i, a ->
                Cell(i, list.size + 1, onClick = { if (selected == null) editing = a else { onPick(a); onDismiss() } }) {
                    CategoryIcon(a)
                    Texts(a.label, if (a.hasTimer) "Com timer" else "Só marcar")
                    if (a.id == selected?.id) Icon(Icons.Check, "Escolhida", tint = colors.primary)
                    if (!a.isBuiltIn) IconButton({ editing = a }) { Icon(Icons.Edit, "Editar ${a.label}", tint = colors.onSurfaceVariant) }
                }
            }
            Cell(list.size, list.size + 1, onClick = { editing = Category(label = "") }) {
                Box(Modifier.size(40.dp), Alignment.Center) { Icon(Icons.Add, null, tint = colors.primary) }
                Text("Nova atividade", style = type.titleMedium, color = colors.primary)
            }
        }
    }
    editing?.let { a ->
        val exists = store.data.activities.any { it.id == a.id }
        ActivityEditor(a, onDelete = if (exists) ({ store.apply { _, _ -> deleteActivity(a.id) } }) else null, onDismiss = { editing = null }) { new ->
            store.apply { _, _ -> saveActivity(new) }
            // A recém-criada já fica escolhida.
            if (selected != null && (!exists || selected.id == new.id)) { onPick(new); if (!exists) onDismiss() }
        }
    }
}

@Composable
fun ActivityEditor(original: Category, onDelete: (() -> Unit)? = null, onDismiss: () -> Unit, onSave: (Category) -> Unit) {
    var a by remember { mutableStateOf(original) }
    var deleting by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    Panel(if (original.label.isEmpty()) "Nova atividade" else "Editar atividade", onDismiss, {
        if (onDelete != null) TextButton({ deleting = true }) { Text("Apagar", color = colors.error) }
        Box(Modifier.weight(1f))
        TextButton(onDismiss) { Text("Cancelar") }
        TextButton({ onSave(a.copy(label = a.label.trim())); onDismiss() }, enabled = a.label.isNotBlank()) { Text("Salvar") }
    }) {
        LaunchedEffect(Unit) { if (original.label.isEmpty()) focus.requestFocus() }
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            CategoryIcon(a, 52.dp)
            OutlinedTextField(a.label, { a = a.copy(label = it) }, Modifier.weight(1f).focusRequester(focus), label = { Text("Nome da atividade") }, singleLine = true,
                shape = RoundedCornerShape(24.dp), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
        }
        Section(footer = if (a.hasTimer) "Você inicia, e o tempo fica sempre à vista." else "Você só marca quando fizer.") {
            SwitchCell("Usar timer", a.hasTimer) { a = a.copy(hasTimer = it) }
        }
        Section("Cor") {
            Options(Category.colors, a.color, { a = a.copy(color = it) }) { key, on ->
                Box(Modifier.size(34.dp).clip(CircleShape).background(accents.of(key)), Alignment.Center) {
                    if (on) Icon(Icons.Check, null, Modifier.size(20.dp), tint = colors.surface)
                }
            }
        }
        Section("Ícone") {
            Options(Category.icons, a.icon, { a = a.copy(icon = it) }) { key, on ->
                Box(Modifier.size(42.dp).clip(CircleShape).background(if (on) accents.of(a) else accents.card), Alignment.Center) {
                    Icon(Icons.activity(key), null, Modifier.size(22.dp), tint = if (on) colors.surface else colors.onSurfaceVariant)
                }
            }
        }
    }
    if (deleting) OptionsDialog("Apagar esta atividade?", "Ela sai da lista. Os blocos que já usam continuam como estão.",
        listOf("Apagar" to { onDelete?.invoke(); onDismiss() }), destructive = true) { deleting = false }
}

@Composable
private fun Options(keys: List<String>, selected: String, onPick: (String) -> Unit, item: @Composable (String, Boolean) -> Unit) = FlowRow {
    keys.forEach { key ->
        val on = key == selected
        Box(Modifier.size(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { onPick(key) }
            .semantics { contentDescription = Category.spoken(key) }, Alignment.Center) { item(key, on) }
    }
}

/** Janela por cima de qualquer tela, com o conteúdo rolando e os botões sempre à vista. */
@Composable
internal fun Panel(title: String, onDismiss: () -> Unit, buttons: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(16.dp).widthIn(max = 480.dp).fillMaxWidth(), RoundedCornerShape(32.dp), colors.surfaceContainerHigh) {
            Column(Modifier.padding(top = 24.dp, bottom = 8.dp)) {
                Text(title, Modifier.padding(horizontal = 24.dp).semantics { heading() }, style = type.headlineSmall)
                Column(Modifier.weight(1f, fill = false).heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), content = content)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.End, Alignment.CenterVertically, content = buttons)
            }
        }
    }
