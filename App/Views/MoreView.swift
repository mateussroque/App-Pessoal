import CoreTransferable
import RotinaCore
import SwiftUI
import UniformTypeIdentifiers

struct MoreView: View {
    @Environment(Store.self) private var store
    @State private var importing = false
    @State private var pendingImport: Data?
    @State private var message: String?

    var body: some View {
        let s = store.data.settings
        NavigationStack {
            Form {
                week
                Section("Meu dia") {
                    MinutePicker(title: "Acordo", minute: Binding(get: { s.wakeMinute }, set: { v in set { $0.wakeMinute = max(DayClock.cutoffMinute, v) } }))
                    MinutePicker(title: "Durmo", minute: bind(\.sleepMinute))
                    Picker("Uso o app com", selection: bind(\.leftHanded)) {
                        Text("Mão direita").tag(false)
                        Text("Mão esquerda").tag(true)
                    }
                }
                Section("Água") {
                    Stepper("Meta: \(litros(s.waterGoalMl))", value: bind(\.waterGoalMl), in: 500...6000, step: 100)
                    Stepper("Copo: \(s.cupMl) ml", value: bind(\.cupMl), in: 100...1000, step: 50)
                    Toggle("Lembretes de água", isOn: bind(\.waterReminders))
                    if s.waterReminders {
                        Picker("Sem beber há", selection: bind(\.waterEveryMinutes)) {
                            ForEach([45, 60, 90, 120, 180], id: \.self) { Text("\($0) min").tag($0) }
                        }
                    }
                }
                Section("Avisos") {
                    Toggle("Lembretes dos blocos", isOn: bind(\.blockReminders))
                    Toggle("Perguntar se fiz, ao terminar", isOn: bind(\.followUps))
                    Toggle("Resumo de manhã e à noite", isOn: bind(\.dailySummaries))
                }
                Section {
                    Toggle("Rotina na Ilha Dinâmica", isOn: bind(\.islandDay))
                    Toggle("Mostrar meu Calendário", isOn: Binding(get: { s.calendarEnabled }, set: setCalendar))
                } header: { Text("Integrações") } footer: {
                    Text("Timers aparecem na Ilha sempre. Siri e Atalhos: procure por \(AppInfo.name) no app Atalhos.")
                }
                backup
                if let exp = SharedGroup.signatureExpiry {
                    Section {
                        LabeledContent("Válido até", value: exp.formatted(.dateTime.weekday().day().month().hour().minute().locale(Locale(identifier: "pt_BR"))))
                    } header: { Text("Instalação") } footer: { Text("Renove pelo computador antes dessa data, sem apagar o app. Seus dados continuam aqui.") }
                }
            }
            .navigationTitle("Mais")
            .navigationBarTitleDisplayMode(.inline)
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json]) { result in
            guard case .success(let url) = result else { return }
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            pendingImport = try? Data(contentsOf: url)
            if pendingImport == nil { message = "Não consegui abrir esse arquivo." }
        }
        .confirmationDialog("Substituir tudo pelo backup?", isPresented: Binding(get: { pendingImport != nil }, set: { if !$0 { pendingImport = nil } }),
                            titleVisibility: .visible, presenting: pendingImport) { raw in
            Button("Substituir", role: .destructive) {
                do { try store.importData(raw); message = "Backup restaurado." } catch { message = "Esse arquivo não é um backup válido." }
            }
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) { Button("OK") {} }
    }

    private var week: some View {
        let clock = store.clock, now = Date()
        let days = (0..<7).reversed().map { clock.adding(-$0, to: store.today) }
        return Section("Últimos 7 dias") {
            HStack {
                ForEach(days, id: \.self) { key in
                    let score = store.data.score(key)
                    VStack(spacing: 6) {
                        Ring(value: score ?? 0, color: (score ?? 0) >= AppData.goodDay ? .green : .orange, width: 5).frame(width: 30, height: 30)
                        Text(RoutineView.short(clock.weekday(key))).font(.caption2).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("\(RoutineView.short(clock.weekday(key))): \(score.map { "\(Int($0 * 100)) por cento" } ?? "sem registro")")
                }
            }
            .padding(.vertical, 4)
            ForEach([RotinaCore.Category.estudo, .treino, .trabalho], id: \.self) { c in
                let m = store.data.minutes(c, lastDays: 7, now, clock)
                LabeledContent { Text(m >= 60 ? "\(m / 60) h \(m % 60) min" : "\(m) min").monospacedDigit() } label: {
                    Label(c.label, systemImage: c.icon).foregroundStyle(c.color)
                }
            }
        }
    }

    private var backup: some View {
        Section {
            ShareLink(item: BackupFile(), preview: SharePreview("Backup do \(AppInfo.name)")) { Label("Salvar backup", systemImage: "square.and.arrow.up") }
            Button { importing = true } label: { Label("Restaurar backup", systemImage: "square.and.arrow.down") }
        } header: { Text("Backup") } footer: { Text("Seus dados ficam só neste iPhone. Apagar o app apaga tudo; guarde um backup no Arquivos de vez em quando.") }
    }

    private func set(_ change: @escaping (inout Settings) -> Void) { store.apply { d, _, _ in change(&d.settings) } }

    private func bind<T>(_ path: WritableKeyPath<Settings, T>) -> Binding<T> {
        Binding(get: { store.data.settings[keyPath: path] }, set: { v in set { $0[keyPath: path] = v } })
    }

    private func setCalendar(_ on: Bool) {
        guard on else { set { $0.calendarEnabled = false }; return }
        Task {
            if await CalendarService.shared.requestAccess() { set { $0.calendarEnabled = true } }
            else { message = "Permita o acesso em Ajustes › Privacidade e Segurança › Calendários." }
        }
    }
}

struct BackupFile: Transferable {
    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .json) { _ in try await Store.shared.exportData() }
            .suggestedFileName("meu-dia-backup.json")
    }
}
