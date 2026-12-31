import androidx.compose.ui.input.key.Key
import app.pessoal.rotina.ui.Router
import app.pessoal.rotina.ui.SessionAction
import app.pessoal.rotina.ui.Sheet
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.Tab

val SHORTCUTS = listOf(
    "Ctrl + 1 a 4" to "Hoje, Tarefas, Rotina, Resumo",
    "Ctrl + N" to "Nova tarefa",
    "Ctrl + T" to "Timer",
    "Ctrl + Espaço" to "Pausar ou continuar o timer",
    "Ctrl + B" to "Beber um copo de água",
    "Esc" to "Voltar",
)

private val TABS = mapOf(Key.One to Tab.TODAY, Key.Two to Tab.TASKS, Key.Three to Tab.ROUTINE, Key.Four to Tab.SUMMARY)

/** Tecla apertada com Ctrl. Falso = não é um atalho, ou agora ele faria perder algo que está sendo editado. */
fun shortcut(key: Key, store: Store, router: Router): Boolean {
    if (!store.data.onboarded || router.reviewing || router.editing) return false
    val tab = TABS[key]
    when {
        tab != null -> { router.sheet = null; router.cover = null; router.tab = tab }
        key == Key.N -> { router.cover = null; router.sheet = Sheet.NewTask }
        key == Key.T -> router.focus(store.data.session != null)
        key == Key.Spacebar && store.data.session != null -> store.session(SessionAction.TOGGLE_PAUSE)
        key == Key.B -> router.say(store.water())
        else -> return false
    }
    return true
}
