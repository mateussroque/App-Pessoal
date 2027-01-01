package app.pessoal.rotina.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Aumente ao trocar a lista: é o que faz a folha aparecer de novo. */
const val NEWS_EDITION = 1

private class News(val icon: ImageVector, val color: Color, val title: String, val text: String)

/** O que mudou desde a última vez. Aparece uma vez depois de atualizar; em Resumo, sempre que a pessoa quiser. */
@Composable
fun NewsPage() {
    val host = LocalHost.current
    val router = LocalRouter.current
    val items = listOfNotNull(
        News(Icons.Tasks, colors.primary, "Tarefas com itens", "Escreva “Mercado: leite, pão e ovos” e marque um por um. Cada tarefa também tem anotações e o próprio timer."),
        News(Icons.Pause, colors.secondary, "Foco em rodadas", "Quando o tempo acabar, toque em Pausa: 5 min de descanso e mais uma rodada igual."),
        News(Icons.Event, accents.streak, "Feriados", "O aviso chega na véspera. Em Hoje, um toque tira o trabalho do dia."),
        News(Icons.Night, colors.secondary, "Férias com data marcada", "Em Hoje, Tirar folga › Escolher as datas. Os avisos param e a sequência continua."),
        News(Icons.Timer, accents.good, "Objetivo da semana", "Em Resumo, toque em uma atividade e escolha quantas horas quer fazer."),
        News(Icons.Edit, colors.tertiary, "Nota do dia", "À noite, em Hoje, conte como foi. As notas ficam em Resumo, nas últimas 4 semanas."),
        if (host.shortcuts.isNotEmpty()) News(Icons.Add, accents.water, "De qualquer programa", "Ligue em Resumo › No computador: Ctrl + Alt + P abre uma tarefa nova. Com o app fechado, o timer fica numa janelinha.")
        else News(Icons.Drop, accents.water, "Configurações rápidas", "Água e timer sem abrir o app. Puxe a tela para baixo, toque em editar e adicione os botões do Prumo."),
        if (host.shortcuts.isEmpty()) News(Icons.Add, colors.primary, "Tarefa de qualquer app", "Selecione um texto ou toque em Compartilhar e escolha Criar tarefa no Prumo.") else null,
    )
    SheetTitle("Novidades")
    Column(Modifier.padding(horizontal = 4.dp, vertical = 24.dp), Arrangement.spacedBy(24.dp)) {
        items.forEach {
            Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp)) {
                Icon(it.icon, null, Modifier.size(28.dp), tint = it.color)
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(it.title, style = type.titleMedium)
                    Text(it.text, style = type.bodyLarge, color = colors.onSurfaceVariant)
                }
            }
        }
    }
    MainButton("Continuar", Modifier.fillMaxWidth()) { router.sheet = null }
}
