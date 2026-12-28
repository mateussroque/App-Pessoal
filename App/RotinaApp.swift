import BackgroundTasks
import RotinaCore
import SwiftUI

@MainActor @Observable
final class Router {
    static let shared = Router()
    enum Tab: Hashable { case hoje, tarefas, foco, rotina, mais }
    var tab: Tab = .hoje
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
                .onOpenURL { url in Router.shared.tab = url.host() == "foco" ? .foco : .hoje }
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
        @Bindable var router = router
        if store.data.onboarded {
            TabView(selection: $router.tab) {
                TodayView().tabItem { Label("Hoje", systemImage: "sun.max.fill") }.tag(Router.Tab.hoje)
                TasksView().tabItem { Label("Tarefas", systemImage: "checklist") }.tag(Router.Tab.tarefas)
                FocusView().tabItem { Label("Foco", systemImage: "timer") }.tag(Router.Tab.foco)
                RoutineView().tabItem { Label("Rotina", systemImage: "calendar") }.tag(Router.Tab.rotina)
                MoreView().tabItem { Label("Mais", systemImage: "ellipsis.circle") }.tag(Router.Tab.mais)
            }
            .fontDesign(.rounded)
        } else {
            OnboardingView().fontDesign(.rounded)
        }
    }
}
