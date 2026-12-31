import Foundation
import Observation
import RotinaCore
import UIKit

/// Mantém este iPhone igual aos outros aparelhos por uma pasta da nuvem da pessoa. Sem servidor e sem conta do Prumo.
/// Cada aparelho grava um arquivo só seu e lê os dos outros. Mesmo comportamento do Sync.kt.
@MainActor @Observable
final class FolderSync {
    static let shared = FolderSync()

    private struct State: Codable { var device: String; var folder: Data; var marks: [String: String] }
    private var state: State?
    var isOn: Bool { state != nil }
    /// Última vez que deu certo.
    private(set) var last: Date?
    private(set) var problem: String?
    /// Os outros aparelhos vistos na pasta.
    private(set) var others: [String] = []

    @ObservationIgnored private var receiving = false
    @ObservationIgnored private var queue: Task<Void, Never>?
    @ObservationIgnored private var soon: Task<Void, Never>?
    private let file = URL.applicationSupportDirectory.appendingPathComponent("sincronia.json")
    private var store: Store { .shared }
    private var name: String { UIDevice.current.name }

    private init() {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-uiReset") { try? FileManager.default.removeItem(at: file) }
        #endif
        state = (try? Data(contentsOf: file)).flatMap { try? JSONDecoder().decode(State.self, from: $0) }
        store.onChange = { [weak self] old, new, now in self?.noticed(old, new, now) }
        if let s = state {
            var f = SyncFile(device: s.device, name: name, data: AppData(), marks: s.marks)
            f.prune(today: store.today, store.clock)
            keep(State(device: s.device, folder: s.folder, marks: f.marks))
        }
    }

    private func noticed(_ old: AppData, _ new: AppData, _ now: Date) {
        guard !receiving, let s = state else { return }
        var f = SyncFile(device: s.device, name: name, data: old, marks: s.marks)
        f.change(to: new, now)
        guard f.marks != s.marks else { return }
        keep(State(device: s.device, folder: s.folder, marks: f.marks))
        soon?.cancel()
        soon = Task {
            try? await Task.sleep(for: .seconds(1.5))
            if !Task.isCancelled { await sync() }
        }
    }

    /// Com o app aberto, olha a pasta de minuto em minuto.
    func watch() async {
        while !Task.isCancelled {
            await sync()
            try? await Task.sleep(for: .seconds(60))
        }
    }

    /// Uma pasta escolhida e o que os outros aparelhos já deixaram nela.
    struct Found: Identifiable {
        let id = UUID()
        var folder: Data
        var files: [SyncFile]
        var hasRoutine: Bool { files.contains { $0.data.onboarded } }
        var names: String { Array(Set(files.map(\.name))).sorted().joined(separator: ", ") }
    }

    func look(_ url: URL) async -> Found? {
        do {
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let folder = try url.bookmarkData()
            let files = try await CloudFolder(bookmark: folder).read()
            problem = nil
            return Found(folder: folder, files: files.values.compactMap(Self.parse))
        } catch {
            problem = "Não consegui abrir essa pasta: \(error.localizedDescription)"
            return nil
        }
    }

    /// Começa a sincronizar. `keep`: junta a rotina daqui com a da pasta, em vez de trocar.
    func start(_ found: Found, keep both: Bool) async {
        let now = Date()
        var me = SyncFile(device: String(UUID().uuidString.prefix(8)), name: name, data: store.data)
        if found.hasRoutine {
            // Por garantia, fica uma cópia do que havia aqui.
            do { try store.exportData().write(to: file.deletingLastPathComponent().appendingPathComponent("rotina-antes-de-sincronizar.json"), options: .atomic) }
            catch { problem = "Não comecei, porque não consegui guardar uma cópia da sua rotina: \(error.localizedDescription)"; return }
            var folder = found.files[0]
            for f in found.files.dropFirst() { folder.merge(f) }
            me.join(folder, keep: both, now)
            receive(me, found.folder)
        } else {
            me.markAll(now)
            keep(State(device: me.device, folder: found.folder, marks: me.marks))
        }
        await sync()
    }

    func stop() async {
        guard let s = state else { return }
        soon?.cancel()
        await queue?.value
        state = nil; last = nil; problem = nil; others = []
        try? FileManager.default.removeItem(at: file)
        try? await CloudFolder(bookmark: s.folder).delete(Self.fileName(s.device))
    }

    func sync() async {
        let before = queue
        let task = Task { await before?.value; await once() }
        queue = task
        await task.value
    }

    private func once() async {
        guard let s = state else { return }
        do {
            let folder = CloudFolder(bookmark: s.folder), mine = Self.fileName(s.device)
            let files = try await folder.read()
            let read = files.filter { $0.key != mine }.sorted { $0.key < $1.key }.compactMap { Self.parse($0.value) }
            // A pessoa pode ter mexido no app durante a leitura: junta com o que há agora.
            guard let now = state else { return }
            var both = SyncFile(device: now.device, name: name, data: store.data, marks: now.marks)
            for f in read { both.merge(f) }
            if both.data != store.data || both.marks != now.marks { receive(both, now.folder) }
            var out = SyncFile(device: now.device, name: name, data: store.data, marks: state?.marks ?? [:])
            out.data.session = nil
            out.data.quiet = [:]
            // Só grava se mudou, para a nuvem não ficar levando o mesmo arquivo.
            if files[mine].flatMap(Self.parse) != out { try await folder.write(mine, JSONEncoder().encode(out)) }
            others = Array(Set(read.map(\.name))).sorted()
            last = Date()
            problem = nil
        } catch {
            problem = "Não consegui sincronizar: \(error.localizedDescription)"
        }
    }

    private func receive(_ new: SyncFile, _ folder: Data) {
        keep(State(device: new.device, folder: folder, marks: new.marks))
        // O que chegou não é mudança deste aparelho; o que o app ajustar em cima disso é.
        receiving = true
        store.apply { d, _, _ in d = new.data }
        receiving = false
        if store.data != new.data { noticed(new.data, store.data, Date()) }
    }

    private func keep(_ new: State) {
        state = new
        do { try JSONEncoder().encode(new).write(to: file, options: .atomic) } catch { problem = "Não consegui salvar: \(error.localizedDescription)" }
    }

    private static func fileName(_ device: String) -> String { "prumo-\(device).json" }
    private static func parse(_ raw: Data) -> SyncFile? { try? JSONDecoder().decode(SyncFile.self, from: raw) }
}

/// A pasta escolhida no app Arquivos. Ler pode baixar da nuvem, então nada aqui roda na tela.
private struct CloudFolder: Sendable {
    let bookmark: Data

    func read() async throws -> [String: Data] {
        try await open { dir in
            var out: [String: Data] = [:]
            for item in try FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) {
                // Ainda não baixado, o iCloud mostra ".nome.icloud" no lugar do arquivo.
                var name = item.lastPathComponent
                if name.hasPrefix("."), name.hasSuffix(".icloud") { name = String(name.dropFirst().dropLast(7)) }
                guard name.hasPrefix("prumo-"), name.hasSuffix(".json"), name != "prumo-backup.json" else { continue }
                out[name] = try coordinate(reading: dir.appendingPathComponent(name)) { try Data(contentsOf: $0) }
            }
            return out
        }
    }

    func write(_ name: String, _ raw: Data) async throws {
        try await open { dir in
            try coordinate(writing: dir.appendingPathComponent(name), .forReplacing) { try raw.write(to: $0, options: .atomic) }
        }
    }

    func delete(_ name: String) async throws {
        try await open { dir in
            try coordinate(writing: dir.appendingPathComponent(name), .forDeleting) { try FileManager.default.removeItem(at: $0) }
        }
    }

    /// A pasta Prumo: a própria escolhida ou uma dentro dela, como nos outros aparelhos.
    private func open<T: Sendable>(_ body: @escaping @Sendable (URL) throws -> T) async throws -> T {
        try await Task.detached(priority: .utility) {
            var stale = false
            let root = try URL(resolvingBookmarkData: bookmark, bookmarkDataIsStale: &stale)
            let scoped = root.startAccessingSecurityScopedResource()
            defer { if scoped { root.stopAccessingSecurityScopedResource() } }
            let dir = root.lastPathComponent == AppInfo.name ? root : root.appendingPathComponent(AppInfo.name, isDirectory: true)
            // Sem criar a pasta de cima: se ela sumiu, é melhor avisar.
            if !FileManager.default.fileExists(atPath: dir.path) { try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: false) }
            return try body(dir)
        }.value
    }

    private func coordinate<T>(reading url: URL, _ body: (URL) throws -> T) throws -> T {
        var failure: NSError?
        var result: Result<T, Error>?
        NSFileCoordinator().coordinate(readingItemAt: url, error: &failure) { u in result = Result { try body(u) } }
        if let failure { throw failure }
        return try result!.get()
    }

    private func coordinate(writing url: URL, _ options: NSFileCoordinator.WritingOptions, _ body: (URL) throws -> Void) throws {
        var failure: NSError?
        var result: Result<Void, Error>?
        NSFileCoordinator().coordinate(writingItemAt: url, options: options, error: &failure) { u in result = Result { try body(u) } }
        if let failure { throw failure }
        try result!.get()
    }
}
