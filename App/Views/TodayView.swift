import EventKit
import RotinaCore
import SwiftUI

struct TodayView: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @Environment(CalendarService.self) private var calendar
    @Environment(\.scenePhase) private var phase
    @State private var editing: RoutineBlock?
    @State private var notificationsOff = false

    var body: some View {
        TimelineView(.everyMinute) { _ in
            let now = Date()
            NavigationStack {
                List {
                    Section { header(now) }.listRowBackground(Color.clear).listRowInsets(.init())
                    notices
                    timeline(now)
                    tasks
                }
                .listSectionSpacing(14)
                .navigationTitle(now.formatted(.dateTime.weekday(.wide).day().month(.wide).locale(Locale(identifier: "pt_BR"))).capitalizedFirst)
                .navigationBarTitleDisplayMode(.inline)
                .safeAreaInset(edge: .bottom, spacing: 0) { bar(now) }
            }
        }
        .sheet(item: $editing) { BlockEditor(block: $0) }
        .task(id: "\(store.today)\(store.data.settings.calendarEnabled)\(phase == .active)") {
            calendar.load(store.today, store.clock, enabled: store.data.settings.calendarEnabled)
            notificationsOff = !(await Notifier.shared.isAuthorized())
        }
        .onReceive(NotificationCenter.default.publisher(for: .EKEventStoreChanged).receive(on: RunLoop.main)) { _ in
            calendar.load(store.today, store.clock, enabled: store.data.settings.calendarEnabled)
        }
    }

    // MARK: Topo (só leitura)

    private func header(_ now: Date) -> some View {
        let log = store.data.log(store.today)
        let score = store.data.score(store.today) ?? 0
        let streak = store.data.streak(now, store.clock)
        return HStack(spacing: 18) {
            ZStack {
                Ring(value: score, width: 9)
                Text("\(Int((score * 100).rounded()))%").font(.headline.monospacedDigit())
            }
            .frame(width: 78, height: 78)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("Progresso do dia: \(Int((score * 100).rounded())) por cento")
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Label("\(litros(log.waterMl)) de \(litros(store.data.settings.waterGoalMl))", systemImage: "drop.fill")
                        .foregroundStyle(Color.agua)
                    Spacer()
                    if streak > 0 {
                        Label("\(streak)", systemImage: "flame.fill").foregroundStyle(.orange)
                            .accessibilityLabel("Sequência de \(streak) dias")
                    }
                }
                .font(.subheadline.weight(.semibold))
                ProgressView(value: min(1, Double(log.waterMl) / Double(max(1, store.data.settings.waterGoalMl))))
                    .tint(.agua)
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 6)
    }

    @ViewBuilder private var notices: some View {
        if let problem = store.problem {
            Section { Label(problem, systemImage: "exclamationmark.triangle.fill").foregroundStyle(.red) }
        }
        if notificationsOff {
            Section {
                Button {
                    Task {
                        if await Notifier.shared.requestPermission() {
                            notificationsOff = false
                            store.refresh()
                        } else if let url = URL(string: UIApplication.openNotificationSettingsURLString) {
                            await UIApplication.shared.open(url)
                        }
                    }
                } label: {
                    Label("Lembretes desligados. Toque para ativar.", systemImage: "bell.slash.fill")
                }
            }
        }
    }

    // MARK: Linha do tempo

    private enum Entry: Identifiable {
        case block(RoutineBlock, Date)
        case event(CalendarService.Event)
        var id: String {
            switch self {
            case .block(let b, _): b.id.uuidString
            case .event(let e): e.id
            }
        }
        var start: Date {
            switch self {
            case .block(_, let d): d
            case .event(let e): e.allDay ? .distantPast : e.start
            }
        }
    }

    private func timeline(_ now: Date) -> some View {
        let key = store.today, clock = store.clock
        let entries = (store.data.blocks(on: key, clock).map { Entry.block($0, clock.date(key, minute: $0.startMinute)) }
            + calendar.events.map(Entry.event)).sorted { $0.start < $1.start }
        return Section("Rotina de hoje") {
            if entries.isEmpty {
                Button { router.tab = .rotina } label: { Label("Nada para hoje. Montar rotina", systemImage: "plus") }
            }
            ForEach(entries) { entry in
                switch entry {
                case .block(let b, let start): blockRow(b, start, now)
                case .event(let e): eventRow(e)
                }
            }
        }
    }

    private func blockRow(_ b: RoutineBlock, _ start: Date, _ now: Date) -> some View {
        let key = store.today
        let status = store.data.status(b.id, on: key)
        let end = start.addingTimeInterval(Double(b.durationMinutes) * 60)
        let isNow = status == nil && start <= now && now < end
        let late = status == nil && now >= end
        let conflict = status == nil ? calendar.conflict(start, end) : nil
        return HandRow {
            CategoryBadge(category: b.category)
            VStack(alignment: .leading, spacing: 2) {
                Text(b.title).font(.body.weight(.semibold))
                    .strikethrough(status == .skipped).foregroundStyle(status == nil ? .primary : .secondary)
                HStack(spacing: 6) {
                    Text("\(start.hhmm)–\(end.hhmm)").monospacedDigit()
                    if isNow { Text("agora").fontWeight(.bold).foregroundStyle(b.category.color) }
                    if late { Text("em aberto").foregroundStyle(.orange) }
                    if status == .offPlan { Text("fora do plano") }
                    if status == .skipped { Text("pulado") }
                }
                .font(.subheadline).foregroundStyle(.secondary)
                if let conflict {
                    Label("Bate com \(conflict.title)", systemImage: "calendar.badge.exclamationmark")
                        .font(.caption).foregroundStyle(.orange).lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        } target: {
            CheckButton(label: b.title, done: status != nil, color: b.category.color,
                        icon: status == .skipped ? "forward.circle.fill" : status == .offPlan ? "circle.lefthalf.filled" : "checkmark.circle.fill") {
                if status != nil { set(b, nil) } else { Task { await Actions.complete(b.id) } }
            }
        }
        .contextMenu {
            if b.category.hasTimer { Button("Iniciar timer", systemImage: "play.fill") { begin(b) } }
            if b.category == .refeicao { Button("Fora do plano", systemImage: "arrow.triangle.branch") { set(b, .offPlan) } }
            Button("Pular hoje", systemImage: "forward.fill") { set(b, .skipped) }
            Button("Editar", systemImage: "pencil") { editing = b }
        }
        .swipeActions(edge: .trailing) {
            Button("Pular") { set(b, .skipped) }.tint(.gray)
            if b.category == .refeicao { Button("Fora do plano") { set(b, .offPlan) }.tint(.orange) }
        }
        .swipeActions(edge: .leading) {
            if b.category.hasTimer { Button("Iniciar") { begin(b) }.tint(b.category.color) }
        }
    }

    private func eventRow(_ e: CalendarService.Event) -> some View {
        HStack(spacing: 12) {
            RoundedRectangle(cornerRadius: 2).fill(e.color).frame(width: 4, height: 34).padding(.horizontal, 18)
            VStack(alignment: .leading, spacing: 2) {
                Text(e.title).font(.body)
                Text(e.allDay ? "Dia todo" : "\(e.start.hhmm)–\(e.end.hhmm)").font(.subheadline).foregroundStyle(.secondary).monospacedDigit()
            }
        }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var tasks: some View {
        let list = store.data.tasksForToday(store.today)
        if !list.isEmpty {
            Section("Tarefas de hoje") { ForEach(list) { TaskRow(task: $0) } }
        }
    }

    // MARK: Área do polegar

    private func bar(_ now: Date) -> some View {
        ThumbBar {
            WaterButton()
            if let s = store.data.session {
                Button { router.tab = .foco } label: { Label(s.title, systemImage: "timer") }
                    .buttonStyle(BigButtonStyle(color: s.category.color))
            } else if let b = store.data.currentBlock(now, store.clock) ?? store.data.nextBlock(now, store.clock) {
                if b.category.hasTimer {
                    Button { begin(b) } label: { Label("Iniciar \(b.title)", systemImage: "play.fill") }
                        .buttonStyle(BigButtonStyle(color: b.category.color))
                } else {
                    Button { Task { await Actions.complete(b.id) } } label: { Label(b.title, systemImage: "checkmark") }
                        .buttonStyle(BigButtonStyle(color: b.category.color))
                        .accessibilityLabel("Marcar \(b.title) como feito")
                }
            } else {
                Button { router.tab = .foco } label: { Label("Foco livre", systemImage: "timer") }
                    .buttonStyle(BigButtonStyle(color: .indigo))
            }
        }
    }

    private func set(_ b: RoutineBlock, _ status: BlockStatus?) {
        store.apply { d, now, clock in d.setStatus(b.id, status, on: clock.key(for: now)) }
    }

    private func begin(_ b: RoutineBlock) {
        store.apply { d, now, clock in d.startSession(block: b, now, clock) }
        router.tab = .foco
    }
}

/// Toque soma um copo; segurar abre outras quantidades e desfazer.
struct WaterButton: View {
    @Environment(Store.self) private var store
    var body: some View {
        let cup = store.data.settings.cupMl
        let count = store.data.log(store.today).water.count
        Menu {
            Button("Desfazer último", systemImage: "arrow.uturn.backward", role: .destructive) {
                store.apply { d, now, clock in d.undoWater(now, clock) }
            }.disabled(count == 0)
            ForEach([750, 500, 350, 200].filter { $0 != cup }, id: \.self) { ml in
                Button("\(ml) ml", systemImage: "drop") { add(ml) }
            }
        } label: {
            Label("\(cup) ml", systemImage: "plus")
        } primaryAction: { add(cup) }
        .menuStyle(.button)
        .buttonStyle(BigButtonStyle(color: .agua, filled: false))
        .frame(maxWidth: 130)
        .sensoryFeedback(.success, trigger: count)
        .accessibilityLabel("Registrar \(cup) mililitros de água")
    }
    private func add(_ ml: Int) { store.apply { d, now, clock in d.addWater(ml, now, clock) } }
}

struct CheckButton: View {
    var label: String
    var done: Bool
    var color: Color
    var icon = "checkmark.circle.fill"
    var action: () -> Void
    var body: some View {
        Button(action: action) {
            Image(systemName: done ? icon : "circle")
                .font(.system(size: 30))
                .foregroundStyle(done ? color : Color.secondary.opacity(0.6))
                .contentTransition(.symbolEffect(.replace))
                .frame(width: 52, height: 52)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.success, trigger: done) { _, new in new }
        .accessibilityLabel(done ? "Desmarcar \(label)" : "Marcar \(label)")
    }
}

extension String {
    var capitalizedFirst: String { prefix(1).uppercased() + dropFirst() }
}
