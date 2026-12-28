import Foundation
import RotinaCore

/// Ponte app → widgets. Ferramentas de instalação gratuita trocam o nome do App Group
/// ao reassinar, então o nome real é lido do perfil embutido em vez de fixo no código.
enum SharedGroup {
    private static let profile: [String: Any]? = {
        guard let url = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision"),
              let raw = try? Data(contentsOf: url),
              let start = raw.range(of: Data("<plist".utf8)),
              let end = raw.range(of: Data("</plist>".utf8), in: start.lowerBound..<raw.endIndex) else { return nil }
        return try? PropertyListSerialization.propertyList(
            from: raw.subdata(in: start.lowerBound..<end.upperBound), format: nil) as? [String: Any]
    }()

    /// Quando a assinatura instalada deixa de valer (7 dias na conta gratuita).
    static var signatureExpiry: Date? { profile?["ExpirationDate"] as? Date }

    private static let container: URL? = {
        let entitlements = profile?["Entitlements"] as? [String: Any]
        let fromProfile = entitlements?["com.apple.security.application-groups"] as? [String] ?? []
        return (fromProfile.sorted() + ["group.app.pessoal.rotina"]).lazy
            .compactMap { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) }.first
    }()

    private static var file: URL? { container?.appendingPathComponent("snapshot.json") }

    static func write(_ snapshot: WidgetSnapshot) {
        guard let file, let data = try? JSONEncoder().encode(snapshot) else { return }
        try? data.write(to: file, options: .atomic)
    }

    static func read() -> WidgetSnapshot? {
        guard let file, let data = try? Data(contentsOf: file) else { return nil }
        return try? JSONDecoder().decode(WidgetSnapshot.self, from: data)
    }
}
