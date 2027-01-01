import EventKit
import RotinaCore
import SwiftUI

struct TodayView: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @Environment(CalendarService.self) private var calendar
    @Environment(\.scenePhase) private var phase
    @State private var notificationsOff = false
    @State private var showDone = false
    @State private var askingOff = false
    @State private var askingCancel = false
    @State private var askingFit = false

    var body: some View {
        TimelineView(.everyMinute) { _ in
            let now = Date()
            let groups = Groups(entries(), now, running: store.data.session?.blockID)
            NavigationStack {
                List {
                    Section { header(now, missed: groups.missed.count + overdue) }
                    notices
                    if let offer = store.data.holidayOffer(on: store.today, store.clock) { Section { holidayRow(offer, store.today) } }
                    section("Agora", groups.now)
                    missed(groups.missed, now)
                    section("A seguir", groups.next)
                    section("Dia todo", groups.allDay)
                    tasks
                    if now >= windDown || !store.data.log(store.today).note.isEmpty { Section("Seu dia") { NoteRow(day: store.today, hint: "Como foi o dia?") } }
                    if (groups.now.isEmpty && groups.next.isEmpty) || now >= windDown { tomorrow }
                    if !groups.done.isEmpty {
                        Section {
                            DisclosureGroup(isExpanded: $showDone) { ForEach(groups.done) { row($0) } } label: {
                                Text(groups.onlyPastEvents ? "Compromissos que já passaram" : "Resolvidos").badge(groups.done.count)
                            }
                        }
                    }
                    Section {
                        Button { router.sheet = .focus } label: {
                            Label(store.data.session == nil ? "Foco livre" : "Abrir timer", systemImage: "timer")
                        }
                        dayOff
                    }
                }
                .animation(.snappy, value: store.data.days)
                .navigationTitle("Hoje")
                .undoInset()
                .nowBarInset()
            }
        }
        .task(id: "\(store.today)\(store.data.settings.calendarEnabled)\(phase == .active)") {
            loadCalendar()
            notificationsOff = !(await Notifier.shared.isAuthorized())
        }
        .onReceive(NotificationCenter.default.publisher(for: .EKEventStoreChanged).receive(on: RunLoop.main)) { _ in loadCalendar() }
    }

    private func loadCalendar() {
        calendar.load(store.today, store.clock, enabled: store.data.settings.calendarEnabled)
    }

    /// Duas horas antes de dormir, o amanhã já aparece para ser preparado.
    private var windDown: Date { store.clock.date(store.today, minute: store.data.settings.sleepMinute).addingTimeInterval(-7200) }
    private var overdue: Int { store.data.tasks.filter { $0.doneAt == nil && ($0.dueDay ?? "9999") < store.today }.count }

    @ViewBuilder private var dayOff: some View {
        let next = store.data.timeOff(from: store.today, store.clock)
        if let next, next.first == store.today {
            Button { store.apply { d, now, clock in d.setOff(days: 0, now, clock) } } label: {
                Label {
                    Text("Voltar à rotina")
                    if next.last > store.today { Text("Folga até \(dayText(next.last))").foregroundStyle(Color.secondary) }
                } icon: { Image(systemName: "arrow.uturn.backward") }
            }
        } else {
            if let next {
                Button { askingCancel = true } label: {
                    Label(next.first == next.last ? "Folga em \(dayText(next.first))" : "Folga de \(dayText(next.first)) a \(dayText(next.last))", systemImage: "calendar")
                }
                .confirmationDialog("Desmarcar essa folga?", isPresented: $askingCancel, titleVisibility: .visible) {
                    Button("Desmarcar", role: .destructive) {
                        store.apply { d, now, clock in d.setOff(days: 0, now, clock) }
                        router.offerUndo("Folga desmarcada") { store.apply { d, _, clock in d.setOff(from: next.first, through: next.last, clock) } }
                    }
                }
            }
            Button("Tirar folga", systemImage: "moon.zzz") { askingOff = true }
                .confirmationDialog("Folga por quanto tempo?", isPresented: $askingOff, titleVisibility: .visible) {
                    ForEach([1, 3, 7], id: \.self) { n in
                        Button(n == 1 ? "Só hoje" : "\(n) dias") { store.apply { d, now, clock in d.setOff(days: n, now, clock) } }
                    }
                    Button("Escolher as datas") { router.sheet = .timeOff }
                } message: { Text("Os blocos saem, os avisos param e sua sequência continua.") }
        }
    }

    private func dayText(_ day: DayKey) -> String { store.clock.midnight(day).formatted(.dateTime.day().month(.abbreviated).locale(ptBR)) }

    // MARK: Resumo do dia

    private func headline(missed: Int, off: Bool, free: Bool) -> String {
        if missed > 0 { return "\(missed) em aberto" }
        if off { return "Dia de folga" }
        return free ? "Dia livre" : "No prumo"
    }

    private func header(_ now: Date, missed: Int) -> some View {
        let log = store.data.log(store.today)
        let goal = store.data.settings.waterGoalMl
        let blocks = store.data.blocks(on: store.today, store.clock)
        let done = blocks.filter { [.done, .offPlan].contains(log.status[$0.id]) }.count
        let streak = store.data.streak(now, store.clock)
        return HStack(spacing: 14) {
            PlumbView(pending: missed)
            VStack(alignment: .leading, spacing: 5) {
                // O dia da rotina, que só vira de madrugada: à 0h30 ainda é o de ontem, como os blocos abaixo.
                Text(store.clock.midnight(store.today).formatted(.dateTime.weekday(.wide).day().month(.wide).locale(ptBR)).capitalizedFirst)
                    .font(.subheadline).foregroundStyle(.secondary)
                Text(headline(missed: missed, off: log.off, free: blocks.isEmpty))
                    .font(.system(.title, design: .rounded, weight: .bold)).contentTransition(.numericText())
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 14) { stats(done, blocks.count, log.waterMl, goal) }
                    VStack(alignment: .leading, spacing: 4) { stats(done, blocks.count, log.waterMl, goal) }
                }
                if streak > 1 { stat("flame.fill", .orange, "\(streak) dias seguidos") }
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 8)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private func stats(_ done: Int, _ total: Int, _ ml: Int, _ goal: Int) -> some View {
        if total > 0 { stat("checkmark.circle.fill", .prumo, "\(done) de \(total)").accessibilityLabel("\(done) de \(total) blocos") }
        stat("drop.fill", .agua, "\(litros(ml)) de \(litros(goal))")
    }

    private func stat(_ icon: String, _ color: Color, _ text: String) -> some View {
        HStack(spacing: 5) {
            Image(systemName: icon).foregroundStyle(color)
            Text(text)
        }
        .font(.subheadline.weight(.medium))
    }

    @ViewBuilder private var notices: some View {
        if let problem = store.problem {
            Section { Label(problem, systemImage: "exclamationmark.triangle.fill").foregroundStyle(.red) }
        }
        if let exp = SharedGroup.signatureExpiry, exp.timeIntervalSinceNow < 48 * 3600 {
            Section {
                Label("Renove o app até \(exp.formatted(.dateTime.weekday(.wide).hour().minute().locale(ptBR)))", systemImage: "arrow.triangle.2.circlepath")
                ShareLink(item: BackupFile(), preview: SharePreview("Backup do \(AppInfo.name)")) { Label("Salvar backup", systemImage: "square.and.arrow.up") }
            } footer: { Text("Renove pelo computador, sem apagar o app.") }
        }
        if notificationsOff {
            Section {
                Button("Ativar lembretes", systemImage: "bell.badge") {
                    Task {
                        if await Notifier.shared.requestPermission() {
                            notificationsOff = false
                            store.refresh()
                        } else if let url = URL(string: UIApplication.openNotificationSettingsURLString) {
                            await UIApplication.shared.open(url)
                        }
                    }
                }
            } footer: { Text("Sem permissão de notificações, o \(AppInfo.name) não consegue te avisar.") }
        }
    }

    // MARK: Linha do tempo

    private enum Entry: Identifiable {
        case block(RoutineBlock, Date, Date, BlockStatus?)
        case event(CalendarService.Event)
        var id: String {
            switch self {
            case .block(let b, _, _, _): b.id.uuidString
            case .event(let e): e.id
            }
        }
        var start: Date {
            switch self {
            case .block(_, let s, _, _): s
            case .event(let e): e.start
            }
        }
        var end: Date {
            switch self {
            case .block(_, _, let e, _): e
            case .event(let e): e.end
            }
        }
    }

    /// O que falta vem primeiro; o que já foi resolvido sai do caminho.
    private struct Groups {
        var now: [Entry] = []
        var next: [Entry] = []
        var missed: [Entry] = []
        var done: [Entry] = []
        var allDay: [Entry] = []
        var onlyPastEvents: Bool { done.allSatisfy { if case .event = $0 { true } else { false } } }
        init(_ all: [Entry], _ date: Date, running: UUID?) {
            for e in all {
                if case .block(_, _, _, let status) = e, status != nil { done.append(e) }
                else if case .event(let ev) = e, ev.allDay { allDay.append(e) }
                // Com o timer ligado, é o que está acontecendo, mesmo fora do horário.
                else if case .block(let b, _, _, _) = e, b.id == running { now.append(e) }
                else if e.start > date { next.append(e) }
                else if e.end > date { now.append(e) }
                else if case .block = e { missed.append(e) }
                else { done.append(e) }
            }
        }
    }

    private func entries() -> [Entry] {
        let key = store.today, clock = store.clock
        let blocks = store.data.blocks(on: key, clock).map { b -> Entry in
            let start = clock.date(key, minute: b.startMinute)
            return .block(b, start, start.addingTimeInterval(Double(b.durationMinutes) * 60), store.data.status(b.id, on: key))
        }
        return (blocks + calendar.events.map(Entry.event)).sorted { $0.start < $1.start }
    }

    @ViewBuilder private func section(_ title: String, _ list: [Entry]) -> some View {
        if !list.isEmpty { Section(title) { ForEach(list) { row($0) } } }
    }

    /// O que passou, e o convite para reorganizar nos horários livres de hoje. Mostra como fica antes de mudar.
    @ViewBuilder private func missed(_ list: [Entry], _ now: Date) -> some View {
        if !list.isEmpty {
            let clock = store.clock
            let fits = store.data.fitMissed(now, clock, busy: calendar.events.filter { !$0.allDay }.compactMap { clock.busy($0.start, $0.end, on: store.today) })
            Section("Ficou em aberto") {
                ForEach(list) { row($0) }
                if !fits.isEmpty {
                    Button("Encaixar no resto do dia", systemImage: "arrow.turn.right.down") { askingFit = true }
                        .confirmationDialog("Encaixar no resto do dia?", isPresented: $askingFit, titleVisibility: .visible) {
                            Button("Encaixar") { store.apply { d, now, clock in d.move(fits, on: clock.key(for: now)) } }
                            Button("Cancelar", role: .cancel) {}
                        } message: { Text("Nos horários livres de hoje, sem mexer no que já está marcado:\n\(shiftsText(fits))") }
                }
            }
        }
    }

    @ViewBuilder private func row(_ entry: Entry) -> some View {
        switch entry {
        case .block(let b, let start, let end, let status): blockRow(b, start, end, status)
        case .event(let e): eventRow(e)
        }
    }

    private func blockRow(_ b: RoutineBlock, _ start: Date, _ end: Date, _ status: BlockStatus?) -> some View {
        let conflict = status == nil ? calendar.conflict(start, end) : nil
        let note = status == .offPlan || status == .skipped ? status?.label : nil
        let moved = store.data.log(store.today).moves[b.id] != nil ? " · só hoje" : ""
        return HandRow {
            Button { router.sheet = .block(b.id, store.today) } label: {
                HStack(spacing: 12) {
                    CategoryIcon(category: b.category)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(b.title).foregroundStyle(status == nil ? .primary : .secondary)
                        Text(note ?? "\(start.hhmm) – \(end.hhmm)\(moved)").font(.subheadline).foregroundStyle(.secondary).monospacedDigit()
                        if let conflict {
                            Label("Bate com \(conflict.title)", systemImage: "calendar.badge.exclamationmark").font(.footnote).foregroundStyle(.orange)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .combine)
            .accessibilityHint("Abre adiar, pular e editar")
        } target: {
            CheckButton(label: b.title, done: status != nil, color: status == .skipped ? .gray : b.category.tint,
                        icon: status == .skipped ? "forward.circle.fill" : "checkmark.circle.fill") {
                if status != nil { set(b, nil) } else { Task { await Actions.complete(b.id) } }
            }
        }
        .contextMenu {
            if status == nil, b.category.hasTimer { Button("Iniciar timer", systemImage: "play.fill") { begin(b) } }
            if b.category == .refeicao { Button("Comi fora do plano", systemImage: "arrow.triangle.branch") { set(b, .offPlan) } }
            if status == nil {
                Button("Adiar 30 min", systemImage: "clock.arrow.circlepath") { postpone(b) }
                Button("Pular hoje", systemImage: "forward.fill") { set(b, .skipped) }
            }
        }
        .swipeActions(edge: .trailing) {
            if status == nil {
                Button("Pular") { set(b, .skipped) }.tint(.gray)
                Button("+30 min") { postpone(b) }.tint(.prumo)
                if b.category == .refeicao { Button("Fora do plano") { set(b, .offPlan) }.tint(.orange) }
            }
        }
        .swipeActions(edge: .leading) {
            if status == nil, b.category.hasTimer { Button("Iniciar", systemImage: "play.fill") { begin(b) }.tint(.prumo) }
        }
    }

    private func eventRow(_ e: CalendarService.Event) -> some View {
        HStack(spacing: 12) {
            Image(systemName: "calendar").font(.callout.weight(.semibold)).foregroundStyle(e.color).frame(width: 34)
            VStack(alignment: .leading, spacing: 2) {
                Text(e.title)
                Text(e.allDay ? "Dia todo" : "\(e.start.hhmm) – \(e.end.hhmm)").font(.subheadline).foregroundStyle(.secondary).monospacedDigit()
            }
        }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var tasks: some View {
        let list = store.data.tasksForToday(store.today)
        if !list.isEmpty { Section("Tarefas") { ForEach(list) { TaskRow(task: $0) } } }
    }

    /// Quando o dia acabou (ou ainda nem começou), a tela mostra o que vem amanhã.
    @ViewBuilder private var tomorrow: some View {
        let key = store.clock.adding(1, to: store.today)
        let list = store.data.blocks(on: key, store.clock).filter { store.data.status($0.id, on: key) == nil }
        let due = store.data.tasks.filter { $0.doneAt == nil && $0.dueDay == key }.sorted(by: AppData.taskOrder)
        let offer = store.data.holidayOffer(on: key, store.clock)
        if !list.isEmpty || !due.isEmpty || offer != nil {
            Section("Amanhã") {
                if let offer { holidayRow(offer, key) }
                ForEach(list) { b in
                    Button { router.sheet = .block(b.id, key) } label: {
                        HStack(spacing: 12) {
                            CategoryIcon(category: b.category)
                            Text(b.title)
                            Spacer()
                            Text(hhmm(b.startMinute)).foregroundStyle(.secondary).monospacedDigit()
                        }
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .accessibilityElement(children: .combine)
                }
                ForEach(due) { TaskRow(task: $0, showsDay: false) }
            }
        }
    }

    /// No feriado, um toque tira o trabalho daquele dia.
    private func holidayRow(_ offer: HolidayOffer, _ day: DayKey) -> some View {
        let when = day == store.today ? "de hoje" : "de amanhã"
        func set(_ out: Bool) { store.apply { d, _, _ in d.setRemoved(offer.blocks, out, on: day) } }
        return Button(offer.removed ? "Voltar com o trabalho \(when)" : "\(offer.name): tirar o trabalho \(when)",
                      systemImage: offer.removed ? "arrow.uturn.backward" : "party.popper") {
            set(!offer.removed)
            router.offerUndo(offer.removed ? "O trabalho voltou" : "Trabalho \(when) retirado") { set(offer.removed) }
        }
    }

    private func postpone(_ b: RoutineBlock) {
        store.apply { d, now, clock in d.postpone(b.id, by: 30, on: clock.key(for: now), now, clock) }
    }

    private func set(_ b: RoutineBlock, _ status: BlockStatus?) {
        store.apply { d, now, clock in d.setStatus(b.id, status, on: clock.key(for: now)) }
    }

    private func begin(_ b: RoutineBlock) {
        store.apply { d, now, clock in d.startSession(block: b, now, clock) }
        FocusMode.shared.follow()
        router.sheet = .focus
    }
}

/// Férias ou viagem: o primeiro e o último dia fora.
struct TimeOffSheet: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var first = Date()
    @State private var last = Date()

    var body: some View {
        let clock = store.clock, today = clock.midnight(store.today)
        let from = clock.key(for: noon(first)), to = max(from, clock.key(for: noon(last)))
        let count = Calendar.current.dateComponents([.day], from: clock.midnight(from), to: clock.midnight(to)).day! + 1
        VStack(spacing: 16) {
            Text("Dias de folga").font(.headline).padding(.top, 24)
            DatePicker("Do dia", selection: $first, in: today..., displayedComponents: .date).frame(minHeight: 44)
            DatePicker("Até", selection: $last, in: first...first.addingTimeInterval(59 * 86_400), displayedComponents: .date).frame(minHeight: 44)
            let back = clock.midnight(clock.adding(1, to: to))
            Text("\(count == 1 ? "1 dia" : "\(count) dias"). A rotina volta dia \(back.formatted(.dateTime.day().month(.wide).locale(ptBR))) (\(back.formatted(.dateTime.weekday(.wide).locale(ptBR)))).")
                .foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading)
            Spacer(minLength: 0)
            Button {
                store.apply { d, _, clock in d.setOff(from: from, through: to, clock) }
                dismiss()
            } label: { WideLabel(text: "Marcar folga") }.primaryAction()
        }
        .padding(.horizontal, 20).padding(.bottom, 12)
        .onAppear { first = noon(today); last = noon(clock.midnight(clock.adding(6, to: store.today))) }
        .onChange(of: first) { old, new in last = max(new, last.addingTimeInterval(new.timeIntervalSince(old))) } // mudar o começo mantém a duração
        .presentationDetents([.height(360), .large])
        .solidSheet()
        .presentationDragIndicator(.visible)
    }

    /// Meio-dia: longe da virada do dia, que no app é às 4h.
    private func noon(_ date: Date) -> Date { Calendar.current.date(bySettingHour: 12, minute: 0, second: 0, of: date) ?? date }
}
