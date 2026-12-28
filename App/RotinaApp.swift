import BackgroundTasks
import RotinaCore
import SwiftUI

@MainActor @Observable
final class Router {
    static let shared = Router()
    enum Tab: Hashable { case hoje, tarefas, rotina, resumo }
    var tab: Tab = .hoje
    /// Folha do timer: em andamento, mostra a sessão; parada, a escolha de foco livre.
    var focusOpen = false
}

@main
struct RotinaApp: App {
    @Environment(\.scenePhase) private var phase
    private static let refreshID = "rotina.refresh"

    init() {
        Notifier.shared.setUp()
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
                    if url.host() == "foco" { Router.shared.focusOpen = true } else { Router.shared.tab = .hoje }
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
        Group { if store.data.onboarded { tabs } else { OnboardingView() } }
            .tint(Color("AccentColor"))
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
            .sheet(isPresented: $router.focusOpen) { FocusSheet() }
    }
}
