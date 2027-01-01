import RotinaCore
import SwiftUI

/// Um dia que já passou: o que aconteceu, e corrigir o que ficou sem marcar.
struct PastView: View {
    @Environment(Store.self) private var store
    var day: DayKey

    var body: some View {
        let log = store.data.log(day)
        let focus = log.sessions.reduce(0) { $0 + $1.minutes }
        List {
            Section {
                ForEach(store.data.pastBlocks(day)) { row($0, log.status[$0.id]) }
                water(log)
                if focus > 0 {
                    HStack(spacing: 12) {
                        Image(systemName: "timer").foregroundStyle(.tint).frame(width: 34)
                        LabeledContent("Foco", value: durationText(focus))
                    }
                }
            } header: { Text(result) } footer: { Text("Esqueceu de marcar? Toque no círculo. O dia e a sequência são refeitos.") }
            Section("Nota") { NoteRow(day: day, hint: "Escrever sobre este dia") }
        }
        .navigationTitle(store.clock.midnight(day).formatted(.dateTime.weekday(.wide).day().month(.wide).locale(ptBR)).capitalizedFirst)
        .navigationBarTitleDisplayMode(.inline)
        .sensoryFeedback(.success, trigger: log.status)
        .nowBarInset()
    }

    private var result: String {
        guard let score = store.data.score(day) else { return store.data.log(day).off ? "Folga" : "Sem registro" }
        let percent = "\(Int(score * 100))% do dia"
        return score >= AppData.goodDay ? percent + ", um dia bom" : percent
    }

    private func row(_ b: RoutineBlock, _ status: BlockStatus?) -> some View {
        HandRow {
            HStack(spacing: 12) {
                CategoryIcon(category: b.category)
                VStack(alignment: .leading, spacing: 2) {
                    Text(b.title)
                    Text(detail(b, status)).font(.subheadline).foregroundStyle(.secondary).monospacedDigit()
                }
                Spacer(minLength: 0)
            }
            .accessibilityElement(children: .combine)
        } target: {
            CheckButton(label: b.title, done: status != nil, color: status == .skipped ? .secondary : b.category.tint,
                        icon: status == .skipped ? "forward.circle.fill" : "checkmark.circle.fill") {
                store.apply { d, _, _ in d.setStatus(b.id, status == .done ? nil : .done, on: day) }
            }
            .accessibilityLabel(status == .done ? "Desmarcar \(b.title)" : "Marcar \(b.title) como feito")
        }
    }

    private func detail(_ b: RoutineBlock, _ status: BlockStatus?) -> String {
        let time = b.durationMinutes == 0 ? "Saiu da rotina depois" : hhmm(b.startMinute)
        guard let status, status != .done else { return time }
        return "\(time) · \(status.label)"
    }

    private func water(_ log: DayLog) -> some View {
        HStack(spacing: 12) {
            Image(systemName: "drop.fill").foregroundStyle(Color.agua).frame(width: 34)
            VStack(alignment: .leading, spacing: 2) {
                Text("Água")
                Text("\(litros(log.waterMl)) de \(litros(log.waterGoalMl))").font(.subheadline).foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
            Stepper("Água", onIncrement: { store.apply { d, _, clock in d.addForgottenWater(d.settings.cupMl, on: day, clock) } },
                    onDecrement: log.water.isEmpty ? nil : { store.apply { d, _, _ in d.removeWater(on: day) } })
                .labelsHidden()
        }
    }
}

/// Como foi o dia, nas palavras da pessoa. Tocar abre para escrever.
struct NoteRow: View {
    @Environment(Store.self) private var store
    var day: DayKey
    var hint: String
    @State private var writing = false

    var body: some View {
        let note = store.data.log(day).note
        Button { writing = true } label: {
            HStack(spacing: 12) {
                Image(systemName: "square.and.pencil").foregroundStyle(.tint).frame(width: 34).accessibilityHidden(true)
                Text(note.isEmpty ? hint : note).foregroundStyle(.primary)
                Spacer(minLength: 0)
            }
            .frame(minHeight: 44).contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityHint(note.isEmpty ? "" : "Abre para editar")
        .sheet(isPresented: $writing) { NoteSheet(day: day, text: note) }
    }
}

/// Salva ao fechar, de qualquer jeito: pelo botão ou puxando a folha.
private struct NoteSheet: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    private let day: DayKey
    private let original: String
    @State private var text: String
    @FocusState private var typing: Bool

    init(day: DayKey, text: String) {
        self.day = day
        original = text
        _text = State(initialValue: text)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Como foi o dia?").font(.headline).frame(maxWidth: .infinity).padding(.top, 24)
            TextField("O que deu certo, o que atrapalhou", text: $text, axis: .vertical)
                .font(.title3).lineLimit(3...8).focused($typing)
            Spacer(minLength: 0)
            Button { dismiss() } label: { WideLabel(text: "Pronto") }.primaryAction()
        }
        .padding(.horizontal, 20).padding(.bottom, 12)
        .onAppear { typing = true }
        .unsaved(text != original)
        // Sem mudança, não grava: outro aparelho pode ter escrito nesse meio-tempo.
        .onDisappear { if text != original { store.apply { d, _, _ in d.setNote(text, on: day) } } }
        .presentationDetents([.medium, .large])
        .solidSheet()
        .presentationDragIndicator(.visible)
    }
}
