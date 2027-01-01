import RotinaCore
import SwiftUI

/// As últimas quatro semanas: os dias, o foco e o que pede um ajuste na rotina.
struct MonthView: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @State private var past: DayKey?
    @State private var shown = 10

    var body: some View {
        let clock = store.clock, now = Date()
        let list = store.data.rhythm(now, clock)
        List {
            month
            focus(now)
            let loads = store.data.loadProgress(now, clock)
            if !loads.isEmpty {
                Section("Cargas") {
                    ForEach(loads) { load($0) }
                }
            }
            if list.isEmpty {
                Section { Text("Com três dias de uso, aparece aqui o que você mais cumpre e o que pede um ajuste.").foregroundStyle(.secondary) }
            } else {
                Section {
                    ForEach(list) { r in
                        VStack(alignment: .leading, spacing: 10) {
                            Button { router.sheet = .edit(r.block, weekday: clock.weekday(store.today)) } label: { row(r) }
                                .buttonStyle(.plain)
                                .accessibilityElement(children: .combine)
                                .accessibilityHint("Abre para editar")
                            if let usual = r.usual { accept(r.block, usual) }
                        }
                    }
                } header: { Text("Seu ritmo") } footer: { Text("O que menos aconteceu vem primeiro. Toque para mudar o horário ou os dias.") }
            }
            notes
        }
        .navigationDestination(item: $past) { PastView(day: $0) }
        .navigationTitle("4 semanas")
        .navigationBarTitleDisplayMode(.inline)
        .undoInset()
        .nowBarInset()
    }

    /// Todas as notas, mesmo as de antes das quatro semanas.
    @ViewBuilder private var notes: some View {
        let list = store.data.notes(before: store.today)
        if !list.isEmpty {
            Section("Notas") {
                ForEach(list.prefix(shown), id: \.self) { day in
                    Button { past = day } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(store.clock.midnight(day).formatted(.dateTime.weekday(.wide).day().month(.wide).locale(ptBR)).capitalizedFirst)
                                .font(.subheadline).foregroundStyle(.secondary)
                            Text(store.data.log(day).note).lineLimit(3)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading).contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .accessibilityElement(children: .combine)
                    .accessibilityHint("Ver o dia")
                }
                if list.count > shown { Button("Mostrar mais") { shown += 30 } }
            }
        }
    }

    private var month: some View {
        let clock = store.clock
        let days = (0..<rhythmDays).reversed().map { clock.adding(-$0, to: store.today) }
        let good = days.filter { (store.data.score($0) ?? 0) >= AppData.goodDay }.count
        return Section {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 7), spacing: 6) {
                // Identificado pela posição: com o dia nos dois, a grade acha que são o mesmo item e some com a primeira semana.
                ForEach(0..<7, id: \.self) { Text(RoutineView.short(clock.weekday(days[$0]))).font(.caption2).foregroundStyle(.secondary) }
                ForEach(days, id: \.self) { day in
                    let score = store.data.score(day)
                    let cell = DayCell(day: day, score: score, off: store.data.log(day).off)
                    if score == nil || day == store.today { cell } else { Button { past = day } label: { cell }.buttonStyle(.plain) }
                }
            }
            .padding(.vertical, 6)
        } header: { Text(good == 1 ? "1 dia bom" : "\(good) dias bons") }
          footer: { Text("Quanto mais forte a cor, mais do dia você cumpriu. Verde é dia bom; a lua é folga. Toque em um dia para ver ou corrigir.") }
    }

    @ViewBuilder private func focus(_ now: Date) -> some View {
        let week = store.data.focusMinutes(weeksAgo: 0, now, store.clock), before = store.data.focusMinutes(weeksAgo: 1, now, store.clock)
        if week + before > 0 {
            Section("Foco") {
                VStack(alignment: .leading, spacing: 2) {
                    Text("\(durationText(week)) nos últimos 7 dias")
                    Text(comparison(week, before)).font(.subheadline).foregroundStyle(.secondary)
                }
            }
        }
    }

    private func comparison(_ week: Int, _ before: Int) -> String {
        if before == 0 { return "Sem foco na semana anterior" }
        if week == before { return "Igual à semana anterior" }
        let change = durationText(abs(week - before))
        return week > before ? "\(change) a mais que na semana anterior" : "\(change) a menos que na semana anterior"
    }

    private func load(_ l: LoadProgress) -> some View {
        let text = l.first == l.last ? kgText(l.last) : "\(kgText(l.first)) → \(kgText(l.last))"
        let color: Color = l.last > l.first ? .green : .secondary
        return LabeledContent(l.name) { Text(text).monospacedDigit().foregroundStyle(color) }
    }

    /// Aceita a hora em que a pessoa já costuma começar, em todos os dias do bloco.
    private func accept(_ b: RoutineBlock, _ usual: Int) -> some View {
        Button("Mudar para \(hhmm(usual))") {
            store.apply { d, now, clock in
                var new = b
                new.startMinute = usual
                d.saveBlock(new, onlyOn: nil, now, clock)
            }
            router.offerUndo("\(b.title) às \(hhmm(usual))") { store.apply { d, now, clock in d.saveBlock(b, onlyOn: nil, now, clock) } }
        }
        .buttonStyle(.bordered).buttonBorderShape(.capsule)
        .frame(minHeight: 44)
        .padding(.leading, 46)
        .accessibilityLabel("Mudar \(b.title) para \(hhmm(usual))")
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

private struct DayCell: View {
    var day: DayKey
    var score: Double?
    var off: Bool

    var body: some View {
        RoundedRectangle(cornerRadius: 10).fill(color).frame(height: 44)
            .overlay { if off { Image(systemName: "moon.zzz.fill").font(.caption2).foregroundStyle(.secondary) } }
            .accessibilityElement()
            .accessibilityLabel(Text(verbatim: "\(day.suffix(2)): \(state)"))
    }

    private var color: Color {
        guard let score else { return Color(.tertiarySystemFill) }
        let base: Color = score >= AppData.goodDay ? .green : .prumo
        return base.opacity(0.15 + 0.85 * min(1, score))
    }

    private var state: String {
        if let score { return "\(Int(score * 100)) por cento" }
        return off ? "folga" : "sem registro"
    }
}
