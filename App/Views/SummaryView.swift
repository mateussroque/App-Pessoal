import CoreTransferable
import RotinaCore
import SwiftUI
import UniformTypeIdentifiers

struct SummaryView: View {
    @Environment(Store.self) private var store
    @State private var importing = false
    @State private var chosen: Data?
    @State private var message: String?
    @State private var past: DayKey?

    var body: some View {
        NavigationStack {
            List {
                week
                Section { NavigationLink { MonthView() } label: { Label("Ver as últimas 4 semanas", systemImage: "square.grid.4x3.fill") } }
                time
                Section("Ajustes") {
                    Button { Router.shared.reviewing = true } label: {
                        Label { Text("Rever minha rotina").foregroundStyle(Color.primary) } icon: { Image(systemName: "list.bullet.clipboard") }
                    }
                    NavigationLink { hoursAndWater } label: { Label("Horários e água", systemImage: "drop") }
                    NavigationLink { ActivitiesView() } label: { Label("Minhas atividades", systemImage: "square.grid.2x2") }
                    NavigationLink { alerts } label: { Label("Avisos", systemImage: "bell") }
                    NavigationLink { QuietView() } label: { Label("Foco por atividade", systemImage: "moon") }
                    NavigationLink { integrations } label: { Label("Ilha, Calendário e Siri", systemImage: "app.connected.to.app.below.fill") }
                    NavigationLink { SyncView() } label: { Label("Sincronizar aparelhos", systemImage: "arrow.triangle.2.circlepath") }
                    NavigationLink { Form { backup }.navigationTitle("Backup").undoInset() } label: { Label("Backup", systemImage: "externaldrive") }
                    Picker(selection: bind(\.leftHanded)) {
                        Text("Direita").tag(false)
                        Text("Esquerda").tag(true)
                    } label: { Label("Mão que uso", systemImage: "hand.point.up.left") }
                }
                Section {
                    Button { Router.shared.sheet = .news } label: {
                        Label { Text("Novidades").foregroundStyle(Color.primary) } icon: { Image(systemName: "sparkles") }
                    }
                }
                if let exp = SharedGroup.signatureExpiry {
                    Section { LabeledContent("Instalação válida até", value: exp.formatted(.dateTime.weekday().day().month().hour().minute().locale(ptBR))) }
                        footer: { Text("Renove pelo computador antes dessa data, sem apagar o app. Seus dados continuam aqui.") }
                }
            }
            .navigationDestination(item: $past) { PastView(day: $0) }
            .navigationTitle("Resumo")
            .nowBarInset()
        }
        .modifier(BackupImporter(isPresented: $importing, chosen: $chosen))
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) { Button("OK", role: .cancel) { message = nil } }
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
                        // Botão desligado apagaria o anel de hoje.
                        if store.data.score(key) == nil || key == store.today { DayRing(day: key) }
                        else { Button { past = key } label: { DayRing(day: key) }.buttonStyle(.plain) }
                    }
                }
            }
            .padding(.vertical, 6)
        } footer: { Text("Um dia é bom quando você cumpre 70% dos blocos e da água. Folga não quebra a sequência.") }
    }

    private var time: some View {
        let now = Date()
        // As de fábrica sempre; as criadas, quando já têm tempo ou objetivo.
        let list = [RotinaCore.Category.estudo, .treino, .trabalho]
            + store.data.activities.filter { store.data.goals[$0.id] != nil || store.data.weekMinutes($0, now, store.clock) > 0 }
        return Section {
            ForEach(list) { c in goal(c, store.data.weekMinutes(c, now, store.clock)) }
        } header: { Text("Foco nesta semana") } footer: { Text("Toque em uma atividade para escolher um objetivo. A semana vai de segunda a domingo.") }
    }

    private func goal(_ c: RotinaCore.Category, _ minutes: Int) -> some View {
        let goal = store.data.goals[c.id] ?? 0
        return Menu {
            Picker("Objetivo por semana", selection: Binding(get: { goal }, set: { v in store.apply { d, _, _ in d.setGoal(v, for: c) } })) {
                Text("Sem objetivo").tag(0)
                ForEach(Set(goalOptions + (goal > 0 ? [goal] : [])).sorted(), id: \.self) { Text("\(durationText($0)) por semana").tag($0) }
            }
        } label: {
            HStack(spacing: 12) {
                CategoryIcon(category: c)
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(c.label)
                        Spacer()
                        if goal > 0, minutes >= goal { Image(systemName: "checkmark.circle.fill").foregroundStyle(.green).accessibilityLabel("Objetivo cumprido") }
                        Text(goalText(minutes, goal)).foregroundStyle(.secondary).monospacedDigit()
                    }
                    if goal > 0 { ProgressView(value: min(1, Double(minutes) / Double(goal))).tint(c.tint).accessibilityHidden(true) }
                }
            }
            .frame(minHeight: 44).contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityHint("Escolher um objetivo por semana")
    }

    private var hoursAndWater: some View {
        let s = store.data.settings
        return Form {
            Section("Meu dia") {
                MinutePicker(title: "Acordo", minute: Binding(get: { s.wakeMinute }, set: { v in set { $0.wakeMinute = max(DayClock.cutoffMinute, v) } }))
                MinutePicker(title: "Durmo", minute: bind(\.sleepMinute))
            }
            Section("Água") {
                AmountPicker.goal(bind(\.waterGoalMl))
                AmountPicker.cup(bind(\.cupMl))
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
                ForEach(["Registrar água no", "Iniciar foco no", "O que vem agora no", "Terminei no", "Nova tarefa no", "Anotar meu dia no"], id: \.self) { Text("“\($0) \(AppInfo.name)”") }
            }
        }
        .navigationTitle("Ilha, Calendário e Siri")
    }

    @ViewBuilder private var backup: some View {
        Section {
            ShareLink(item: BackupFile(), preview: SharePreview("Backup do \(AppInfo.name)")) { Label("Salvar backup", systemImage: "square.and.arrow.up") }
            Button { importing = true } label: { Label("Restaurar backup", systemImage: "square.and.arrow.down") }
        } footer: { Text("\(FolderSync.shared.isOn ? "" : "Seus dados ficam só neste iPhone. ")Apagar o app apaga tudo; guarde um backup no Arquivos de vez em quando.") }
        let copies = store.copies
        if !copies.isEmpty {
            Section {
                ForEach(copies, id: \.self) { day in
                    Button { chosen = store.copy(of: day) } label: {
                        Label(store.clock.midnight(day).formatted(.dateTime.weekday(.wide).day().month(.wide).locale(ptBR)).capitalizedFirst, systemImage: "clock.arrow.circlepath")
                    }
                }
            } header: { Text("Voltar para como estava") } footer: { Text("O app guarda sozinho como cada dia terminou, nos últimos 7 dias de uso.") }
        }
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

/// Um dia da semana no Resumo. Toque para ver ou corrigir.
private struct DayRing: View {
    @Environment(Store.self) private var store
    var day: DayKey

    var body: some View {
        let score = store.data.score(day), off = store.data.log(day).off
        let isGood = (score ?? 0) >= AppData.goodDay
        let name = RoutineView.short(store.clock.weekday(day))
        VStack(spacing: 6) {
            ZStack {
                Ring(value: score ?? 0, color: isGood ? .green : .prumo, width: 5)
                if off { Image(systemName: "moon.zzz.fill").font(.caption2).foregroundStyle(.secondary) }
                if isGood { Image(systemName: "checkmark").font(.caption2.bold()).foregroundStyle(.green) }
            }
            .frame(width: 34, height: 34)
            Text(name).font(.caption2)
                .foregroundStyle(day == store.today ? .primary : .secondary).fontWeight(day == store.today ? .bold : .regular)
        }
        .frame(maxWidth: .infinity)
        .contentShape(.rect)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: "\(name): \(spoken(score, off))"))
    }

    private func spoken(_ score: Double?, _ off: Bool) -> String {
        if let score { return "\(Int(score * 100)) por cento" }
        return off ? "folga" : "sem registro"
    }
}
