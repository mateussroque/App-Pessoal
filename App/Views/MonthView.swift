import RotinaCore
import SwiftUI

/// As últimas quatro semanas: os dias, o foco e o que pede um ajuste na rotina.
struct MonthView: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router

    var body: some View {
        let clock = store.clock, now = Date()
        let list = store.data.rhythm(now, clock)
        List {
            month
            focus(now)
            let loads = store.data.loadProgress(now, clock)
            if !loads.isEmpty {
                Section("Cargas") {
                    ForEach(loads) { l in
                        LabeledContent(l.name) {
                            Text(l.first == l.last ? kgText(l.last) : "\(kgText(l.first)) → \(kgText(l.last))").monospacedDigit()
                                .foregroundStyle(l.last > l.first ? AnyShapeStyle(.green) : AnyShapeStyle(.secondary))
                        }
                    }
                }
            }
            if list.isEmpty {
                Section { Text("Com três dias de uso, aparece aqui o que você mais cumpre e o que pede um ajuste.").foregroundStyle(.secondary) }
            } else {
                Section {
                    ForEach(list) { r in
                        Button { router.sheet = .edit(r.block, weekday: clock.weekday(store.today)) } label: { row(r) }
                            .buttonStyle(.plain)
                            .accessibilityElement(children: .combine)
                            .accessibilityHint("Abre para editar")
                    }
                } header: { Text("Seu ritmo") } footer: { Text("O que menos aconteceu vem primeiro. Toque para mudar o horário ou os dias.") }
            }
        }
        .navigationTitle("4 semanas")
        .navigationBarTitleDisplayMode(.inline)
        .nowBarInset()
    }

    private var month: some View {
        let clock = store.clock
        let days = (0..<rhythmDays).reversed().map { clock.adding(-$0, to: store.today) }
        let good = days.filter { (store.data.score($0) ?? 0) >= AppData.goodDay }.count
        return Section {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 7), spacing: 6) {
                ForEach(days.prefix(7), id: \.self) { Text(RoutineView.short(clock.weekday($0))).font(.caption2).foregroundStyle(.secondary) }
                ForEach(days, id: \.self) { day in
                    let score = store.data.score(day)
                    let off = store.data.log(day).off
                    RoundedRectangle(cornerRadius: 10)
                        .fill(score.map { ($0 >= AppData.goodDay ? Color.green : .prumo).opacity(0.15 + 0.85 * min(1, $0)) } ?? Color(.tertiarySystemFill))
                        .frame(height: 36)
                        .overlay { if off { Image(systemName: "moon.zzz.fill").font(.caption2).foregroundStyle(.secondary) } }
                        .accessibilityElement()
                        .accessibilityLabel("\(day.suffix(2)): \(score.map { "\(Int($0 * 100)) por cento" } ?? (off ? "folga" : "sem registro"))")
                }
            }
            .padding(.vertical, 6)
        } header: { Text(good == 1 ? "1 dia bom" : "\(good) dias bons") }
          footer: { Text("Quanto mais forte a cor, mais do dia você cumpriu. Verde é dia bom; a lua é folga.") }
    }

    @ViewBuilder private func focus(_ now: Date) -> some View {
        let week = store.data.focusMinutes(weeksAgo: 0, now, store.clock), before = store.data.focusMinutes(weeksAgo: 1, now, store.clock)
        if week + before > 0 {
            Section("Foco") {
                VStack(alignment: .leading, spacing: 2) {
                    Text("\(durationText(week)) nos últimos 7 dias")
                    Text(before == 0 ? "Sem foco na semana anterior" : week == before ? "Igual à semana anterior"
                        : "\(durationText(abs(week - before))) a \(week > before ? "mais" : "menos") que na semana anterior")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
            }
        }
    }

    private func row(_ r: Rhythm) -> some View {
        HStack(spacing: 12) {
            CategoryIcon(category: r.block.category)
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(r.block.title)
                    Spacer()
                    Text("\(r.done) de \(r.planned)").foregroundStyle(.secondary).monospacedDigit()
                }
                ProgressView(value: r.rate).tint(r.block.category.tint).accessibilityHidden(true)
                if let usual = r.usual {
                    Text("Marcado às \(hhmm(r.block.startMinute)), você costuma começar às \(hhmm(usual))").font(.footnote).foregroundStyle(.orange)
                }
            }
        }
        .contentShape(.rect)
    }
}
