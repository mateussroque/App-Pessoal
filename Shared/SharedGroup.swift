import Foundation
import RotinaCore
import Security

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
    static var signatureExpiry: Date? {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-uiExpira") { return Date(timeIntervalSinceNow: 30 * 3600) }
        #endif
        return profile?["ExpirationDate"] as? Date
    }

    private static let container: URL? = {
        let entitlements = profile?["Entitlements"] as? [String: Any]
        let fromProfile = entitlements?["com.apple.security.application-groups"] as? [String] ?? []
        return (fromProfile.sorted() + ["group.app.pessoal.rotina"]).lazy
            .compactMap { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) }.first
    }()

    private static var file: URL? { container?.appendingPathComponent("snapshot.json") }

    static func write(_ snapshot: WidgetSnapshot) {
        guard let data = try? JSONEncoder().encode(snapshot) else { return }
        if let file { try? data.write(to: file, options: .atomic) }
        writeKeychain(data)
    }

    static func read() -> WidgetSnapshot? {
        // Se o instalador deu um App Group diferente a cada parte, o arquivo não existe aqui: vale o Keychain.
        let data = file.flatMap { try? Data(contentsOf: $0) } ?? readKeychain()
        return data.flatMap { try? JSONDecoder().decode(WidgetSnapshot.self, from: $0) }
    }

    // MARK: Plano B: grupo de Keychain da equipe

    /// O perfil gratuito costuma liberar "TEAMID.*", comum ao app e ao widget.
    private static let query: [String: Any]? = {
        let entitlements = profile?["Entitlements"] as? [String: Any]
        let groups = entitlements?["keychain-access-groups"] as? [String] ?? []
        guard let wildcard = groups.first(where: { $0.hasSuffix(".*") && !$0.hasPrefix("com.apple") }) else { return nil }
        return [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: "rotina.snapshot",
            kSecAttrAccount as String: "widget",
            kSecAttrAccessGroup as String: String(wildcard.dropLast()) + "rotina.shared",
        ]
    }()

    private static func writeKeychain(_ data: Data) {
        guard let query else { return }
        let values: [String: Any] = [kSecValueData as String: data,
                                     kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        if SecItemUpdate(query as CFDictionary, values as CFDictionary) == errSecItemNotFound {
            SecItemAdd(query.merging(values) { $1 } as CFDictionary, nil)
        }
    }

    private static func readKeychain() -> Data? {
        guard var q = query else { return nil }
        q[kSecReturnData as String] = true
        var out: CFTypeRef?
        return SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess ? out as? Data : nil
    }
}
