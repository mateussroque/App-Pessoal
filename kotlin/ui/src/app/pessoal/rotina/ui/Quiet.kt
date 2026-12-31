package app.pessoal.rotina.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.ActiveSession
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.QuietRule
import app.pessoal.rotina.core.QuietRule.People
import app.pessoal.rotina.core.allActivities

private fun Store.setQuiet(id: String, rule: QuietRule?) = apply { _, _ -> copy(quiet = if (rule == null) quiet - id else quiet + (id to rule)) }

/** "Favoritos podem ligar", o que mais importa saber de relance. */
private fun QuietRule.summary(): String = when (calls) {
    People.NONE -> if (repeatCallers) "Só quem insiste na ligação" else "Ninguém interrompe"
    People.STARRED -> "Favoritos podem ligar"
    People.CONTACTS -> "Contatos podem ligar"
    People.ANYONE -> "Qualquer pessoa pode ligar"
}

private fun People.label() = when (this) {
    People.NONE -> "Ninguém"
    People.STARRED -> "Favoritos"
    People.CONTACTS -> "Contatos"
    People.ANYONE -> "Todos"
}

/** Quais atividades silenciam o aparelho e quem ainda passa. */
@Composable
fun ColumnScope.QuietSettings(control: QuietControl) {
    val store = LocalStore.current
    val device = LocalHost.current.device
    LocalRouter.current.resumed // de volta dos ajustes, a permissão pode ter mudado
    val quiet = store.data.quiet
    var editing by remember { mutableStateOf<Category?>(null) }
    if (!control.allowed && quiet.isNotEmpty()) Section(footer = "Na lista que abrir, toque em Prumo e permita. É uma vez só.") {
        Cell(onClick = control::ask, color = colors.primaryContainer) {
            Icon(Icons.Quiet, null, tint = colors.onPrimaryContainer)
            Text("Permitir o Não Perturbe", Modifier.weight(1f), style = type.titleMedium, color = colors.onPrimaryContainer)
            Icon(Icons.More, null, tint = colors.onPrimaryContainer)
        }
    }
    Section(footer = "Enquanto o timer corre, o $device fica em Não Perturbe. Ao pausar ou terminar, o som volta. O aviso de fim do timer toca sempre.") {
        val list = store.data.allActivities.filter { it.hasTimer }
        list.forEachIndexed { i, a ->
            val rule = quiet[a.id]
            fun toggle(on: Boolean) {
                store.setQuiet(a.id, if (on) QuietRule() else null)
                if (on && !control.allowed) control.ask()
            }
            val switch = Modifier.clip(segment(i, list.size)).background(accents.card)
                .toggleable(rule != null, role = Role.Switch, onValueChange = ::toggle)
                .semantics { contentDescription = "Silenciar em ${a.label}" }.heightIn(min = 64.dp).padding(horizontal = 16.dp)
            // Ligada, a linha se divide: de um lado quem passa, do outro o interruptor.
            if (rule != null && control.picksPeople) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
                Cell(i, list.size, Modifier.weight(1f), onClick = { editing = a }, clickLabel = "Escolher quem pode interromper") {
                    CategoryIcon(a)
                    Texts(a.label, rule.summary())
                    Icon(Icons.More, null, tint = colors.onSurfaceVariant)
                }
                Row(switch, verticalAlignment = Alignment.CenterVertically) { Switch(true, null) }
            } else Row(switch.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                CategoryIcon(a)
                Texts(a.label)
                Switch(rule != null, null)
            }
        }
    }
    if (!control.picksPeople) Section(footer = "O Windows guarda quem pode interromper em “Definir notificações prioritárias”.") {
        Cell(onClick = control::openSystem) {
            Icon(Icons.Settings, null, tint = colors.primary)
            Text("Escolher quem pode interromper", Modifier.weight(1f), style = type.bodyLarge)
            Icon(Icons.More, null, tint = colors.onSurfaceVariant)
        }
    }
    editing?.let { a -> QuietPanel(a, quiet[a.id] ?: QuietRule(), { store.setQuiet(a.id, it) }) { editing = null } }
}

@Composable
private fun QuietPanel(a: Category, rule: QuietRule, onChange: (QuietRule) -> Unit, onDismiss: () -> Unit) =
    Panel("Durante ${a.label}", onDismiss, { TextButton(onDismiss) { Text("Pronto") } }) {
        Section(footer = "Favoritos são os contatos com estrela. Alarmes tocam sempre.") {
            PickCell("Quem pode ligar", People.entries, rule.calls, { it.label() }, 0, 3) { onChange(rule.copy(calls = it)) }
            PickCell("Quem pode mandar mensagem", People.entries, rule.messages, { it.label() }, 1, 3) { onChange(rule.copy(messages = it)) }
            SwitchCell("Deixar passar quem liga duas vezes seguidas", rule.repeatCallers, 2, 3) { onChange(rule.copy(repeatCallers = it)) }
        }
    }

/** No timer: mostra se esta atividade silencia o aparelho, e um toque muda. */
@Composable
fun QuietChip(s: ActiveSession, over: Boolean) {
    val control = LocalHost.current.quiet ?: return
    if (over) return Spacer(Modifier.height(20.dp)) // o som já voltou
    val a = s.category
    val store = LocalStore.current
    LocalRouter.current.resumed
    val chosen = a.id in store.data.quiet
    val on = chosen && control.allowed
    Row(
        Modifier.padding(bottom = 16.dp).heightIn(min = 48.dp).clip(CircleShape)
            .toggleable(on, role = Role.Switch) {
                if (on) return@toggleable store.setQuiet(a.id, null)
                if (!chosen) store.setQuiet(a.id, QuietRule())
                if (!control.allowed) control.ask()
            }.padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Quiet, null, Modifier.size(20.dp), tint = if (on) colors.primary else colors.onSurfaceVariant)
        Text(if (!on) "Silenciar em ${a.label}" else if (s.isPaused) "Não Perturbe em pausa" else "Não Perturbe ligado", style = type.titleSmall, color = if (on) colors.primary else colors.onSurfaceVariant)
    }
}
