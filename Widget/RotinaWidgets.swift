import AppIntents
import RotinaCore
import SwiftUI
import WidgetKit

@main
struct RotinaWidgets: WidgetBundle {
    var body: some Widget {
        NowWidget()
        WaterWidget()
        RotinaLiveActivity()
    }
}

struct SnapshotEntry: TimelineEntry {
    var date: Date
    var snapshot: WidgetSnapshot?
}

struct SnapshotProvider: TimelineProvider {
    func placeholder(in context: Context) -> SnapshotEntry { .init(date: .now, snapshot: nil) }
    func getSnapshot(in context: Context, completion: @escaping (SnapshotEntry) -> Void) {
        completion(.init(date: .now, snapshot: SharedGroup.read()))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<SnapshotEntry>) -> Void) {
        let now = Date(), clock = DayClock()
        guard let s = SharedGroup.read() else {
            completion(.init(entries: [.init(date: now, snapshot: nil)], policy: .after(now.addingTimeInterval(3600))))
            return
        }
        // Uma entrada a cada início/fim de bloco e na virada do dia: muda sozinho, sem abrir o app.
        let turn = clock.date(clock.adding(1, to: clock.key(for: now)), minute: DayClock.cutoffMinute)
        let nextTurn = clock.date(clock.adding(2, to: clock.key(for: now)), minute: DayClock.cutoffMinute)
        let dates = Set(s.items.flatMap { [$0.start, $0.end] } + [turn, nextTurn]).filter { $0 > now }.sorted().prefix(40)
        completion(.init(entries: ([now] + dates).map { .init(date: $0, snapshot: s) }, policy: .atEnd))
    }
}

private struct OpenApp: View {
    var body: some View {
        Label("Abra o app", systemImage: "sun.max.fill").font(.caption).foregroundStyle(.secondary)
    }
}

struct NowWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "agora", provider: SnapshotProvider()) { NowWidgetView(entry: $0).containerBackground(.background, for: .widget) }
            .configurationDisplayName("Agora e próximos")
            .description("O bloco atual e o que vem depois.")
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular])
    }
}

struct NowWidgetView: View {
    @Environment(\.widgetFamily) private var family
    var entry: SnapshotEntry

    var body: some View {
        if let s = entry.snapshot, !s.isExpired(entry.date, DayClock()) {
            let items = s.upcoming(entry.date)
            let missed = s.missed(entry.date, DayClock())
            if let first = items.first {
                if family == .accessoryRectangular {
                    VStack(alignment: .leading) {
                        Text(caption(first)).font(.caption)
                        Label(first.title, systemImage: first.category.symbol).font(.headline).lineLimit(1)
                        if items.count > 1 { Text("depois \(items[1].title)").font(.caption).lineLimit(1) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                } else {
                    HStack(alignment: .top, spacing: 16) {
                        VStack(alignment: .leading, spacing: 4) {
                            Image(systemName: first.category.symbol).font(.title3).foregroundStyle(first.category.tint)
                            Spacer(minLength: 0)
                            Text(caption(first)).font(.caption).foregroundStyle(.secondary)
                            Text(first.title).font(.headline).lineLimit(2)
                            if first.start <= entry.date {
                                Button(intent: CompleteBlockIntent(first.id.uuidString)) { Label("Feito", systemImage: "checkmark").font(.caption.bold()) }
                                    .tint(first.category.tint)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        if family == .systemMedium {
                            VStack(alignment: .leading, spacing: 8) {
                                ForEach(items.dropFirst().prefix(3), id: \.start) { i in
                                    HStack(spacing: 6) {
                                        Image(systemName: i.category.symbol).foregroundStyle(i.category.tint).frame(width: 18)
                                        Text(i.title).lineLimit(1)
                                        Spacer(minLength: 2)
                                        Text(i.start.hhmm).foregroundStyle(.secondary).monospacedDigit()
                                    }
                                    .font(.caption)
                                }
                                Spacer(minLength: 0)
                                WaterLine(entry: entry, snapshot: s)
                            }
                            .frame(maxWidth: .infinity)
                        }
                    }
                }
            } else if missed > 0 {
                Label("\(missed) em aberto", systemImage: "circle.dashed").font(.headline)
            } else {
                Label("Nada pendente", systemImage: "checkmark.seal.fill").font(.headline)
            }
        } else { OpenApp() }
    }

    private func caption(_ i: WidgetSnapshot.Item) -> String {
        i.start <= entry.date ? "Agora, até \(i.end.hhmm)" : "Próximo, \(i.start.hhmm)"
    }
}

private struct WaterLine: View {
    var entry: SnapshotEntry
    var snapshot: WidgetSnapshot
    var body: some View {
        HStack {
            Text("\(litros(snapshot.water(entry.date, DayClock()))) de \(litros(snapshot.waterGoalMl))").font(.caption2).foregroundStyle(.secondary)
            Spacer(minLength: 2)
            Button(intent: LogWaterIntent()) { Image(systemName: "drop.fill").font(.caption) }.tint(.agua)
                .accessibilityLabel("Registrar um copo de água")
        }
    }
}

struct WaterWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "agua", provider: SnapshotProvider()) { WaterWidgetView(entry: $0).containerBackground(.background, for: .widget) }
            .configurationDisplayName("Água")
            .description("Toque para somar um copo.")
            .supportedFamilies([.systemSmall, .accessoryCircular])
    }
}

struct WaterWidgetView: View {
    @Environment(\.widgetFamily) private var family
    var entry: SnapshotEntry
    var body: some View {
        if let s = entry.snapshot, !s.isExpired(entry.date, DayClock()) {
            let ml = s.water(entry.date, DayClock())
            let value = min(1, Double(ml) / Double(max(1, s.waterGoalMl)))
            if family == .accessoryCircular {
                Button(intent: LogWaterIntent()) {
                    Gauge(value: value) { Image(systemName: "drop.fill") } currentValueLabel: { Text(String(format: "%.1f", Double(ml) / 1000)) }
                        .gaugeStyle(.accessoryCircular)
                }
                .buttonStyle(.plain)
            } else {
                VStack(alignment: .leading, spacing: 6) {
                    Label("Água", systemImage: "drop.fill").font(.caption.bold()).foregroundStyle(Color.agua)
                    Spacer(minLength: 0)
                    Text(litros(ml)).font(.title2.bold())
                    ProgressView(value: value).tint(.agua)
                    Button(intent: LogWaterIntent()) { Label("\(s.cupMl) ml", systemImage: "plus").font(.caption.bold()).frame(maxWidth: .infinity) }.tint(.agua)
                }
            }
        } else { OpenApp() }
    }
}
