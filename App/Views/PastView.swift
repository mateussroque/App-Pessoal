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
        }
        .navigationTitle(store.clock.midnight(day).formatted(.dateTime.weekday(.wide).day().month(.wide).locale(ptBR)).capitalizedFirst)
        .navigationBarTitleDisplayMode(.inline)
        .sensoryFeedback(.success, trigger: log.status)
        .nowBarInset()
    }

    private var result: String {
        let score = store.data.score(day) ?? 0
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
