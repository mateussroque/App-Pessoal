import SwiftUI
import UIKit

/// Segurar o ícone do app: nova tarefa, foco e água. O SwiftUI não avisa qual foi tocado, por isso os dois delegates.
@MainActor
enum IconAction: String {
    case tarefa, foco, agua

    static func run(_ item: UIApplicationShortcutItem) {
        guard let action = IconAction(rawValue: item.type), Store.shared.data.onboarded else { return }
        let router = Router.shared
        switch action {
        case .tarefa: router.tab = .tarefas; router.sheet = .newTask
        case .foco: router.sheet = .focus
        case .agua: router.tab = .hoje; router.sheet = nil; Task { _ = await Actions.logWater(nil) }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        if let item = options.shortcutItem { IconAction.run(item) } // o app estava fechado
        let config = UISceneConfiguration(name: nil, sessionRole: session.role)
        config.delegateClass = SceneDelegate.self
        return config
    }
}

final class SceneDelegate: NSObject, UIWindowSceneDelegate {
    func windowScene(_ windowScene: UIWindowScene, performActionFor item: UIApplicationShortcutItem) async -> Bool {
        IconAction.run(item)
        return true
    }
}
