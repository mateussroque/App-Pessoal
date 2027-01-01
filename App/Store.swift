import Foundation
import Observation
import RotinaCore
import WidgetKit

/// Única fonte de verdade. Toda mudança passa por `apply`, que salva e
/// atualiza notificações, Ilha Dinâmica e widgets.
@MainActor @Observable
final class Store {
    static let shared = Store()

    private(set) var data = AppData()
    private(set) var problem: String?
    /// Cada mudança, para a sincronização saber o que mudou e quando.
    @ObservationIgnored var onChange: ((_ old: AppData, _ new: AppData, _ now: Date) -> Void)?
    @ObservationIgnored private(set) var loaded = false
    @ObservationIgnored private var effects: Task<Void, Never>?

    var clock: DayClock { DayClock() }
    var today: DayKey { clock.key(for: Date()) }

    private let file: URL = {
        let dir = URL.applicationSupportDirectory
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("rotina.json")
    }()

    private init() { load() }

    private func load() {
        guard !loaded else { return }
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-uiReset") {
            try? FileManager.default.removeItem(at: file)
            try? FileManager.default.removeItem(at: copiesFolder)
        }
        #endif
        guard FileManager.default.fileExists(atPath: file.path) else { loaded = true; return }
        // iPhone recém-reiniciado e ainda bloqueado: o arquivo existe mas não abre.
        // Fica sem carregar (e sem gravar) até conseguir ler, para nunca sobrescrever com vazio.
        guard let raw = try? Data(contentsOf: file) else { return }
        do {
            data = try JSONDecoder().decode(AppData.self, from: raw)
        } catch {
            let copy = file.deletingLastPathComponent()
                .appendingPathComponent("rotina-ilegivel-\(Int(Date().timeIntervalSince1970)).json")
            try? raw.write(to: copy)
            problem = "Não consegui ler seus dados salvos. Guardei o arquivo. Em Resumo › Backup, volte para um dia anterior ou restaure um backup."
        }
        loaded = true
    }

    @discardableResult
    func apply(_ change: (inout AppData, Date, DayClock) -> Void) -> Task<Void, Never> {
        load()
        guard loaded else { return Task {} }
        var next = data
        let now = Date()
        next.closeForgottenSession(now, clock)
        next.advanceSteps(now, clock)
        change(&next, now, clock)
        next.refreshPlan(now, clock)
        if next != data {
            let old = data
            data = next
            save()
            onChange?(old, next, now)
        }
        return sync()
    }

    /// Reagenda tudo a partir do estado atual (ao abrir o app, em segundo plano…).
    @discardableResult
    func refresh() -> Task<Void, Never> { apply { _, _, _ in } }

    /// Espera a Ilha, os widgets e os lembretes acompanharem a última mudança.
    func settle() async { await effects?.value }

    private func save() {
        keepCopy()
        do {
            try JSONEncoder().encode(data).write(to: file, options: .atomic)
            problem = nil
        } catch {
            problem = "Não consegui salvar: \(error.localizedDescription)"
        }
    }

    private func sync() -> Task<Void, Never> {
        let previous = effects
        let task = Task { @MainActor in
            await previous?.value // uma de cada vez, senão duas filas de lembretes se misturam
            let snapshot = data, clock = clock, now = Date()
            await Island.sync(snapshot, clock, now: now) // primeiro: é o que está na tela após um toque
            SharedGroup.write(WidgetSnapshot(snapshot, clock, now: now))
            WidgetCenter.shared.reloadAllTimelines()
            await Notifier.shared.reschedule(snapshot, clock, now: now)
        }
        effects = task
        return task
    }

    // MARK: Cópias automáticas

    private var copiesFolder: URL { file.deletingLastPathComponent().appendingPathComponent("copias") }

    /// Na primeira mudança de cada dia, guarda como o último dia usado terminou. Ficam os 7 mais recentes.
    private func keepCopy() {
        let files = FileManager.default
        guard problem == nil, let changed = try? files.attributesOfItem(atPath: file.path)[.modificationDate] as? Date else { return }
        let day = clock.key(for: changed), copy = copiesFolder.appendingPathComponent("\(day).json")
        guard day < today, !files.fileExists(atPath: copy.path) else { return }
        try? files.createDirectory(at: copiesFolder, withIntermediateDirectories: true)
        try? files.copyItem(at: file, to: copy)
        for old in copies.dropFirst(7) { try? files.removeItem(at: copiesFolder.appendingPathComponent("\(old).json")) }
    }

    /// Dias com cópia, do mais novo ao mais antigo.
    var copies: [DayKey] {
        let names = (try? FileManager.default.contentsOfDirectory(atPath: copiesFolder.path)) ?? []
        return names.filter { $0.hasSuffix(".json") }.map { String($0.dropLast(5)) }.sorted(by: >)
    }

    #if DEBUG
    /// Como se o app já viesse sendo usado: as cópias de ontem e de anteontem.
    func pretendCopies() {
        try? FileManager.default.createDirectory(at: copiesFolder, withIntermediateDirectories: true)
        for n in 1...2 { try? exportData().write(to: copiesFolder.appendingPathComponent("\(clock.adding(-n, to: today)).json")) }
    }
    #endif

    func copy(of day: DayKey) -> Data? { try? Data(contentsOf: copiesFolder.appendingPathComponent("\(day).json")) }

    // MARK: Backup

    func exportData() throws -> Data {
        let e = JSONEncoder()
        e.outputFormatting = [.prettyPrinted, .sortedKeys]
        return try e.encode(data)
    }

    func importData(_ raw: Data) throws {
        let backup = try JSONDecoder().decode(AppData.self, from: raw)
        loaded = true
        apply { d, _, _ in d = backup }
    }
}
