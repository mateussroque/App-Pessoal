import BackgroundTasks
import RotinaCore
import SwiftUI

@MainActor @Observable
final class Router {
    static let shared = Router()
    enum Tab: Hashable { case hoje, tarefas, rotina, resumo }
    var tab: Tab = .hoje
    /// A pessoa pediu para rever a rotina inteira.
    var reviewing = false
    /// A revisão começa pela fala.
    var telling = false
    /// O dia que a pessoa está contando. Fica guardado até a rotina ser salva.
    var story = ""

    /// O que acabou de mudar numa tarefa e como voltar atrás. Some sozinho.
    struct Undo: Identifiable {
        let id = UUID()
        var text: String
        var action: () -> Void
    }
    var undo: Undo?
    func offerUndo(_ text: String, _ action: @escaping () -> Void) {
        undo = Undo(text: text, action: action)
        AccessibilityNotification.Announcement("\(text). Dá para desfazer.").post()
    }

    /// Uma folha por vez para o app inteiro. Trocar o valor troca a folha.
    enum Sheet: Identifiable, Equatable {
        /// Timer: em andamento, mostra a sessão; parado, a escolha de foco livre.
        case focus
        /// Escolher atividade e tempo para trabalhar em uma tarefa.
        case task(UUID)
        case block(UUID, DayKey)
        case edit(RoutineBlock, weekday: Int)
        /// Como ligar o Foco do iPhone nesta atividade.
        case quiet(RotinaCore.Category)
        case news
        case newTask
        case editTask(WorkTask)
        /// Férias com data marcada.
        case timeOff
        var id: String {
            switch self {
            case .focus: "foco"
            case .task(let id): "tarefa-\(id)"
            case .block(let id, let day): "bloco-\(id)-\(day)"
            case .edit(let b, let wd): "editar-\(b.id)-\(wd)"
            case .quiet(let a): "silencio-\(a.id)"
            case .news: "novidades"
            case .newTask: "nova-tarefa"
            case .timeOff: "ferias"
            case .editTask(let t): "editar-tarefa-\(t.id)"
            }
        }
    }
    var sheet: Sheet?
    /// Há algo escrito e ainda não salvo na folha aberta.
    var editing: Bool { !unsaved.isEmpty }
    @ObservationIgnored var unsaved: Set<UUID> = []
    /// Pedido de fora da tela (aviso, Ilha, ícone do app): não pode jogar fora o que a pessoa está escrevendo.
    func show(_ new: Sheet?) { if !editing { sheet = new } }
}

@main
struct RotinaApp: App {
    @UIApplicationDelegateAdaptor private var delegate: AppDelegate
    @Environment(\.scenePhase) private var phase
    private static let refreshID = "rotina.refresh"

    init() {
        Notifier.shared.setUp()
        UIDatePicker.appearance().minuteInterval = 5 // a roda anda de 5 em 5
        #if DEBUG
        DemoData.seedIfAsked()
        #endif
        _ = FolderSync.shared // já de olho: uma mudança pela Ilha, pela Siri ou por um aviso também conta
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(Store.shared)
                .environment(Router.shared)
                .environment(CalendarService.shared)
                .environment(\.locale, Locale(identifier: "pt_BR"))
                .onOpenURL(perform: open)
        }
        .onChange(of: phase) { _, new in
            if new == .active { Store.shared.refresh(); FocusMode.shared.opened() }
            if new == .background { scheduleRefresh() }
        }
        .backgroundTask(.appRefresh(Self.refreshID)) {
            await scheduleRefresh()
            // Os lembretes primeiro: a nuvem pode demorar mais que o tempo que o iOS dá.
            await Store.shared.refresh().value
            await FolderSync.shared.sync()
            await Store.shared.settle()
        }
    }

    private func open(_ url: URL) {
        switch url.host() {
        case "foco": Router.shared.show(.focus)
        case "tarefas": Router.shared.tab = .tarefas
        case "resumo": Router.shared.tab = .resumo
        case "atalho": FocusMode.shared.answered(url.lastPathComponent)
        case "iniciar":
            // Da Ilha, quando a atividade liga o Foco: só com o app aberto o iOS deixa chamar o atalho.
            guard let id = UUID(uuidString: url.lastPathComponent) else { return }
            Task {
                await Actions.start(id)
                Router.shared.show(.focus)
                FocusMode.shared.follow()
            }
        default: Router.shared.tab = .hoje
        }
    }

    /// Pede ao iOS para acordar o app e renovar a fila de lembretes. O iOS decide quando.
    @MainActor private func scheduleRefresh() {
        let r = BGAppRefreshTaskRequest(identifier: Self.refreshID)
        r.earliestBeginDate = Date(timeIntervalSinceNow: 4 * 3600)
        try? BGTaskScheduler.shared.submit(r)
    }
}

struct RootView: View {
    @Environment(\.scenePhase) private var phase
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router

    var body: some View {
        Group { if store.data.onboarded, !router.reviewing { tabs } else { OnboardingView(data: store.data) } }
            .tint(.prumo)
            .modifier(FocusAlerts(isTop: router.sheet == nil))
            .task(id: phase) { if phase == .active { await FolderSync.shared.watch() } }
            .onAppear { News.showOnce(store, router) }
            #if DEBUG
            .preferredColorScheme(ProcessInfo.processInfo.arguments.contains("-uiDark") ? .dark : nil)
            #endif
    }

    private var tabs: some View {
        @Bindable var router = router
        return TabView(selection: $router.tab) {
                TodayView().tabItem { Label("Hoje", systemImage: "sun.max.fill") }.tag(Router.Tab.hoje)
                TasksView().tabItem { Label("Tarefas", systemImage: "checklist") }.tag(Router.Tab.tarefas)
                RoutineView().tabItem { Label("Rotina", systemImage: "calendar") }.tag(Router.Tab.rotina)
                SummaryView().tabItem { Label("Resumo", systemImage: "chart.bar.fill") }.tag(Router.Tab.resumo)
            }
            .modifier(NowAccessory())
            .sheet(item: $router.sheet) { sheet in
                Group {
                    switch sheet {
                    case .focus: FocusSheet()
                    case .task(let id): FocusSheet(task: id)
                    case .block(let id, let day): BlockSheet(id: id, day: day)
                    case .edit(let b, let wd): BlockEditor(block: b, weekday: wd)
                    case .quiet(let a): NavigationStack { QuietGuide(activity: a) }
                    case .news: NewsView()
                    case .newTask: QuickTask()
                    case .timeOff: TimeOffSheet()
                    case .editTask(let t): TaskEditor(task: t)
                    }
                }
                .modifier(FocusAlerts(isTop: true))
            }
    }
}
