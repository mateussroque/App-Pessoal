import CoreTransferable
import RotinaCore
import SwiftUI
import UniformTypeIdentifiers

struct SummaryView: View {
    @Environment(Store.self) private var store
    @State private var importing = false
    @State private var pendingImport: Data?
    @State private var message: String?

    var body: some View {
        NavigationStack {
            List {
                week
                time
                Section("Ajustes") {
                    NavigationLink { hoursAndWater } label: { Label("Horários e água", systemImage: "drop") }
                    NavigationLink { alerts } label: { Label("Avisos", systemImage: "bell") }
                    NavigationLink { integrations } label: { Label("Ilha, Calendário e Siri", systemImage: "app.connected.to.app.below.fill") }
                    NavigationLink { Form { backup }.navigationTitle("Backup") } label: { Label("Backup", systemImage: "externaldrive") }
                    Picker(selection: bind(\.leftHanded)) {
                        Text("Direita").tag(false)
                        Text("Esquerda").tag(true)
                    } label: { Label("Mão que uso", systemImage: "hand.point.up.left") }
                }
                if let exp = SharedGroup.signatureExpiry {
                    Section { LabeledContent("Instalação válida até", value: exp.formatted(.dateTime.weekday().day().month().hour().minute().locale(ptBR))) }
                        footer: { Text("Renove pelo computador antes dessa data, sem apagar o app. Seus dados continuam aqui.") }
                }
            }
            .navigationTitle("Resumo")
            .nowBarInset()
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
        let clock = store.clock
        let days = (0..<7).reversed().map { clock.adding(-$0, to: store.today) }
        let good = days.filter { (store.data.score($0) ?? 0) >= AppData.goodDay }.count
        let streak = store.data.streak(Date(), clock)
        return Section {
            VStack(alignment: .leading, spacing: 14) {
                VStack(alignment: .leading, spacing: 2) {
                    if days.filter({ store.data.score($0) != nil }).count < 2, good == 0 {
                        Text("Dia 1").font(.system(.largeTitle, design: .rounded, weight: .bold))
                        Text("Sua semana começa hoje").foregroundStyle(.secondary)
                    } else {
                        Text(good == 1 ? "1 dia bom" : "\(good) dias bons").font(.system(.largeTitle, design: .rounded, weight: .bold))
                        Text(streak > 1 ? "\(streak) seguidos" : "nos últimos 7 dias").foregroundStyle(.secondary)
                    }
                }
                HStack {
                    ForEach(days, id: \.self) { key in
                        let score = store.data.score(key), isGood = (score ?? 0) >= AppData.goodDay
                        VStack(spacing: 6) {
                            ZStack {
                                Ring(value: score ?? 0, color: isGood ? .green : .prumo, width: 5)
                                if isGood { Image(systemName: "checkmark").font(.caption2.bold()).foregroundStyle(.green) }
                            }
                            .frame(width: 34, height: 34)
                            Text(RoutineView.short(clock.weekday(key))).font(.caption2)
                                .foregroundStyle(key == store.today ? .primary : .secondary).fontWeight(key == store.today ? .bold : .regular)
                        }
                        .frame(maxWidth: .infinity)
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel("\(RoutineView.short(clock.weekday(key))): \(score.map { "\(Int($0 * 100)) por cento" } ?? "sem registro")")
                    }
                }
            }
            .padding(.vertical, 6)
        } footer: { Text("Um dia é bom quando você cumpre 70% dos blocos e da água.") }
    }

    private var time: some View {
        Section("Tempo de foco na semana") {
            ForEach([RotinaCore.Category.estudo, .treino, .trabalho], id: \.self) { c in
                let m = store.data.minutes(c, lastDays: 7, Date(), store.clock)
                HStack(spacing: 12) {
                    CategoryIcon(category: c)
                    Text(c.label)
                    Spacer()
                    Text(m < 60 ? "\(m) min" : m % 60 == 0 ? "\(m / 60) h" : "\(m / 60) h \(m % 60) min").foregroundStyle(.secondary).monospacedDigit()
                }
            }
        }
    }

    private var hoursAndWater: some View {
        let s = store.data.settings
        return Form {
            Section("Meu dia") {
                MinutePicker(title: "Acordo", minute: Binding(get: { s.wakeMinute }, set: { v in set { $0.wakeMinute = max(DayClock.cutoffMinute, v) } }))
                MinutePicker(title: "Durmo", minute: bind(\.sleepMinute))
            }
            Section("Água") {
                Stepper("Meta: \(litros(s.waterGoalMl))", value: bind(\.waterGoalMl), in: 500...6000, step: 100)
                Stepper("Copo: \(s.cupMl) ml", value: bind(\.cupMl), in: 100...1000, step: 50)
            }
        }
        .navigationTitle("Horários e água")
    }

    private var alerts: some View {
        let s = store.data.settings
        return Form {
            Section {
                Toggle("Blocos da rotina", isOn: bind(\.blockReminders))
                Toggle("Perguntar se fiz, ao terminar", isOn: bind(\.followUps))
                Toggle("Resumo de manhã e à noite", isOn: bind(\.dailySummaries))
            }
            Section {
                Toggle("Água", isOn: bind(\.waterReminders))
                if s.waterReminders {
                    Picker("Depois de", selection: bind(\.waterEveryMinutes)) {
                        ForEach([45, 60, 90, 120, 180], id: \.self) { Text("\($0) min").tag($0) }
                    }
                }
            } footer: { Text("Conta a partir do último copo e para quando você bate a meta.") }
        }
        .navigationTitle("Avisos")
    }

    private var integrations: some View {
        let s = store.data.settings
        return Form {
            Section {
                Toggle("Rotina na Ilha Dinâmica", isOn: bind(\.islandDay))
            } footer: { Text("Mostra o bloco atual ou o próximo. O timer aparece na Ilha mesmo com isto desligado.") }
            Section {
                Toggle("Calendário do iPhone", isOn: Binding(get: { s.calendarEnabled }, set: setCalendar))
            } footer: { Text("Seus compromissos aparecem em Hoje. O app só lê, nunca altera.") }
            Section("Diga à Siri") {
                ForEach(["Registrar água no", "Iniciar foco no", "O que vem agora no", "Nova tarefa no"], id: \.self) { Text("“\($0) \(AppInfo.name)”") }
            }
        }
        .navigationTitle("Integrações")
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
            .suggestedFileName("prumo-backup.json")
    }
}
