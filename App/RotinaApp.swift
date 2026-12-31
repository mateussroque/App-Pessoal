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

    /// Uma folha por vez para o app inteiro. Trocar o valor troca a folha.
    enum Sheet: Identifiable, Equatable {
        /// Timer: em andamento, mostra a sessão; parado, a escolha de foco livre.
        case focus
        case block(UUID, DayKey)
        case edit(RoutineBlock, weekday: Int)
        var id: String {
            switch self {
            case .focus: "foco"
            case .block(let id, let day): "bloco-\(id)-\(day)"
            case .edit(let b, let wd): "editar-\(b.id)-\(wd)"
            }
        }
    }
    var sheet: Sheet?
}

@main
struct RotinaApp: App {
    @Environment(\.scenePhase) private var phase
    private static let refreshID = "rotina.refresh"

    init() {
        Notifier.shared.setUp()
        UIDatePicker.appearance().minuteInterval = 5 // a roda anda de 5 em 5
        #if DEBUG
        DemoData.seedIfAsked()
        #endif
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(Store.shared)
                .environment(Router.shared)
                .environment(CalendarService.shared)
                .environment(\.locale, Locale(identifier: "pt_BR"))
                .onOpenURL { url in
                    if url.host() == "foco" { Router.shared.sheet = .focus } else { Router.shared.tab = .hoje }
                }
        }
        .onChange(of: phase) { _, new in
            if new == .active { Store.shared.refresh() }
            if new == .background { scheduleRefresh() }
        }
        .backgroundTask(.appRefresh(Self.refreshID)) {
            await scheduleRefresh()
            await Store.shared.refresh().value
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
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router

    var body: some View {
        Group { if store.data.onboarded, !router.reviewing { tabs } else { OnboardingView(data: store.data) } }
            .tint(.prumo)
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
                switch sheet {
                case .focus: FocusSheet()
                case .block(let id, let day): BlockSheet(id: id, day: day)
                case .edit(let b, let wd): BlockEditor(block: b, weekday: wd)
                }
            }
    }
}
