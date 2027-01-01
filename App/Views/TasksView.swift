import RotinaCore
import SwiftUI

struct TasksView: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @State private var adding = false

    var body: some View {
        let today = store.today
        let open = store.data.tasks.filter { $0.doneAt == nil }.sorted(by: AppData.taskOrder)
        let done = store.data.tasks.filter { $0.doneAt != nil }.sorted { $0.doneAt! > $1.doneAt! }
        NavigationStack {
            List {
                late(open.filter { ($0.dueDay ?? "9999") < today })
                group("Hoje", open.filter { $0.dueDay == today })
                group("Próximas", open.filter { ($0.dueDay ?? "") > today })
                group("Sem data", open.filter { $0.dueDay == nil })
                group("Concluídas", Array(done.prefix(20)))
            }
            .animation(.snappy, value: store.data.tasks)
            .overlay {
                if store.data.tasks.isEmpty {
                    ContentUnavailableView("Nenhuma tarefa", systemImage: "checklist", description: Text("Toque em + para anotar a primeira."))
                }
            }
            .navigationTitle("Tarefas")
            .safeAreaInset(edge: .bottom, spacing: 0) {
                HStack(spacing: 0) {
                    if !store.data.settings.leftHanded { UndoPill().layoutPriority(1) }
                    AddButton(label: "Nova tarefa") { adding = true }
                    if store.data.settings.leftHanded { UndoPill().layoutPriority(1) }
                }
                .padding(.horizontal, 20).padding(.bottom, 12)
            }
            .nowBarInset()
        }
        .sheet(isPresented: $adding) { QuickTask() }
    }

    @ViewBuilder private func late(_ list: [WorkTask]) -> some View {
        if !list.isEmpty {
            Section("Atrasadas") {
                ForEach(list) { TaskRow(task: $0) }
                let late = store.data.movable(store.today)
                if !late.isEmpty {
                    Button("Passar para hoje", systemImage: "arrow.uturn.forward") {
                        store.apply { d, now, clock in d.bringForward(clock.key(for: now)) }
                        router.offerUndo(late.count == 1 ? "Passou para hoje" : "\(late.count) passaram para hoje") { store.apply { d, _, _ in d.restore(late) } }
                    }
                        .frame(minHeight: 44)
                }
            }
        }
    }

    @ViewBuilder private func group(_ title: String, _ list: [WorkTask]) -> some View {
        if !list.isEmpty { Section(title) { ForEach(list) { TaskRow(task: $0) } } }
    }
}

/// Folha curta com o teclado já aberto. Retorno adiciona e deixa pronta para a próxima.
private struct QuickTask: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var due = Due.hoje
    @State private var added = 0
    @State private var minute: Int?
    /// A pessoa não quis o dia ou a hora que o texto dizia.
    @State private var plain = false
    @FocusState private var typing: Bool
    enum Due: String, CaseIterable { case hoje = "Hoje", amanha = "Amanhã", semData = "Sem data" }

    private var heard: SpokenTask? {
        guard !plain else { return nil }
        let t = SpokenTask(hearing: text, today: store.today, nowMinute: store.clock.minute(of: Date()), store.clock)
        return t.day != nil || t.important || !t.items.isEmpty ? t : nil
    }

    var body: some View {
        let heard = heard
        VStack(spacing: 16) {
            TextField("O que precisa ser feito?", text: $text)
                .font(.title3).focused($typing).submitLabel(.next).onSubmit(add)
                .padding(.top, 28)
            if let heard {
                Button { plain = true } label: {
                    HStack(spacing: 8) {
                        Text([heard.important ? "Importante" : nil, heard.day.map { dayName($0, store) }, heard.minute.map(hhmm), heard.repeats?.text, heard.items.isEmpty ? nil : "\(heard.items.count) itens"].compactMap { $0 }.joined(separator: " · "))
                        Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                    }
                    .font(.subheadline.weight(.semibold)).padding(.horizontal, 14).frame(minHeight: 44)
                    .background(.tint.opacity(0.15), in: .capsule)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityHint("Não usar")
            }
            if heard?.day == nil {
                Picker("Prazo", selection: $due) { ForEach(Due.allCases, id: \.self) { Text($0.rawValue) } }.pickerStyle(.segmented)
            }
            if due != .semData, heard?.day == nil {
                HStack {
                    if let m = minute {
                        MinutePicker(title: "Lembrar às", minute: Binding(get: { m }, set: { minute = $0 }))
                        Button { minute = nil } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary).frame(width: 44, height: 44) }
                            .accessibilityLabel("Tirar horário")
                    } else {
                        Button("Lembrar em um horário", systemImage: "bell") {
                            minute = suggestedMinute(due == .hoje, store)
                            if minute == nil { due = .amanha; minute = 9 * 60 }
                        }
                        Spacer()
                    }
                }
                .frame(minHeight: 44)
            }
            Button { add(); dismiss() } label: { WideLabel(text: "Adicionar") }
                .primaryAction()
                .disabled(text.trimmingCharacters(in: .whitespaces).isEmpty)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 20)
        .onAppear { typing = true }
        .sensoryFeedback(.success, trigger: added)
        .presentationDetents([.height(280)])
        .solidSheet()
        .presentationDragIndicator(.visible)
    }

    private func add() {
        guard !text.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        let told = heard
        let choice = due
        let title = told?.title ?? text
        let at = told?.day != nil ? told?.minute : due == .semData ? nil : minute
        store.apply { d, now, clock in
            let today = clock.key(for: now)
            d.addTask(title, due: told?.day ?? (choice == .hoje ? today : choice == .amanha ? clock.adding(1, to: today) : nil), now)
            d.tasks[d.tasks.count - 1].dueMinute = at
            d.tasks[d.tasks.count - 1].important = told?.important ?? false
            d.tasks[d.tasks.count - 1].repeats = told?.repeats
            d.tasks[d.tasks.count - 1].items = told.flatMap { t in t.items.isEmpty ? nil : t.items.map { TaskItem(text: $0) } }
        }
        text = ""
        minute = nil
        plain = false
        added += 1
        typing = true
    }
}

struct TaskRow: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @State private var editing = false
    /// O editor fechou pedindo o timer: uma folha só abre depois que a outra some.
    @State private var timing = false
    var task: WorkTask
    /// Falso quando o título da seção já diz o dia.
    var showsDay = true

    var body: some View {
        HandRow {
            Button { editing = true } label: {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        if task.important { Image(systemName: "exclamationmark").foregroundStyle(.red).fontWeight(.bold).accessibilityLabel("Importante") }
                        Text(task.title)
                            .foregroundStyle(task.doneAt == nil ? .primary : .secondary)
                    }
                    if let detail { Text(detail).font(.subheadline).foregroundStyle(overdue ? .red : .secondary) }
                    if let note = task.note { Text(note).font(.subheadline).foregroundStyle(.secondary).lineLimit(2) }
                }
                .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
        } target: {
            CheckButton(label: task.title, done: task.doneAt != nil, color: .prumo) {
                let finishing = task.doneAt == nil
                store.apply { d, now, clock in d.setTask(task.id, done: finishing, now, clock) }
                if finishing { router.offerUndo("Concluída") { store.apply { d, now, clock in d.setTask(task.id, done: false, now, clock) } } } else { router.undo = nil }
            }
        }
        .swipeActions(edge: .trailing) {
            Button("Apagar", role: .destructive) {
                store.apply { d, _, _ in d.tasks.removeAll { $0.id == task.id } }
                router.offerUndo("Tarefa apagada") { store.apply { d, _, _ in d.restore([task]) } }
            }
            if task.doneAt == nil {
                Button("Amanhã") {
                    store.apply { d, now, clock in
                        if let i = d.tasks.firstIndex(where: { $0.id == task.id }) { d.tasks[i].dueDay = clock.adding(1, to: clock.key(for: now)) }
                    }
                    router.offerUndo("Passou para amanhã") { store.apply { d, _, _ in d.restore([task]) } }
                }.tint(.orange)
            }
        }
        .swipeActions(edge: .leading) {
            if task.doneAt == nil { Button("Timer", systemImage: "timer") { router.sheet = .task(task.id) }.tint(.prumo) }
        }
        .sheet(isPresented: $editing, onDismiss: {
            if timing { timing = false; router.sheet = .task(task.id) }
        }) { TaskEditor(task: task, timing: $timing) }
    }

    private var overdue: Bool { task.doneAt == nil && (task.dueDay ?? "9999") < store.today }
    private var detail: String? {
        let parts = [when, task.repeats?.text, task.itemsText].compactMap { $0 }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }
    private var when: String? {
        guard let day = task.dueDay else { return nil }
        // A seção já diz "Hoje".
        if day == store.today || !showsDay { return task.dueMinute.map(hhmm) }
        let name = day == store.clock.adding(1, to: store.today) ? "Amanhã"
            : store.clock.midnight(day).formatted(.dateTime.day().month(.abbreviated).locale(ptBR))
        return task.dueMinute.map { "\(name), \(hhmm($0))" } ?? name
    }
}

@MainActor private func dayName(_ day: DayKey, _ store: Store) -> String {
    if day == store.today { return "Hoje" }
    if day == store.clock.adding(1, to: store.today) { return "Amanhã" }
    return store.clock.midnight(day).formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated).locale(ptBR))
}

/// Se for hoje, o próximo horário livre da rotina ou, com o dia cheio, a próxima hora cheia; 09:00 nos outros dias.
/// nil = o dia está virando, só amanhã.
@MainActor private func suggestedMinute(_ today: Bool, _ store: Store) -> Int? {
    guard today else { return 9 * 60 }
    let clock = store.clock, now = Date()
    return store.data.freeMinute(30, after: DayClock.order(clock.minute(of: now)) + 5, on: store.today, clock) ?? clock.nextHour(after: now)
}

struct TaskEditor: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var task: WorkTask
    @Binding private var timing: Bool
    @State private var original: WorkTask
    @State private var adding = ""
    @FocusState private var typingItem: Bool

    init(task: WorkTask, timing: Binding<Bool>) {
        _original = State(initialValue: task)
        _timing = timing
        _task = State(initialValue: task)
    }

    var body: some View {
        let clock = store.clock
        Form {
            TextField("Tarefa", text: $task.title, axis: .vertical)
            TextField("Anotações", text: Binding(get: { task.note ?? "" }, set: { task.note = $0.isEmpty ? nil : $0 }), axis: .vertical).lineLimit(1...6)
            Section { items }
            Toggle("Importante", isOn: $task.important)
            Toggle("Com data", isOn: Binding(
                get: { task.dueDay != nil },
                set: { task.setDay($0 ? store.today : nil, clock) }))
            if let day = task.dueDay {
                DatePicker("Data", selection: Binding(
                    get: { clock.midnight(day) },
                    set: { task.setDay(clock.key(for: clock.calendar.date(bySettingHour: 12, minute: 0, second: 0, of: $0) ?? $0), clock) }),
                    displayedComponents: .date)
                Picker("Repetir", selection: $task.repeats) {
                    Text("Nunca").tag(TaskRepeat?.none)
                    ForEach(task.repeatOptions(clock), id: \.self) { Text($0.text).tag(TaskRepeat?.some($0)) }
                }
                Toggle("Lembrar em um horário", isOn: Binding(
                    get: { task.dueMinute != nil }, set: { on in
                        task.dueMinute = on ? suggestedMinute(day == store.today, store) : nil
                        if on, task.dueMinute == nil { task.setDay(clock.adding(1, to: store.today), clock); task.dueMinute = 9 * 60 }
                    }))
                if let m = task.dueMinute { MinutePicker(title: "Horário", minute: Binding(get: { m }, set: { task.dueMinute = $0 })) }
            }
            if original.doneAt == nil {
                Button("Iniciar timer", systemImage: "timer") {
                    save()
                    timing = true
                    dismiss()
                }
                .disabled(title.isEmpty)
            }
        }
        .bottomActions {
            SaveBar(dirty: dirty, canSave: !title.isEmpty) {
                save()
                dismiss()
            }
        }
        .interactiveDismissDisabled(dirty)
        .presentationDetents([.medium, .large])
        .solidSheet()
        .presentationDragIndicator(.visible)
    }

    private var title: String { task.title.trimmingCharacters(in: .whitespaces) }
    private var dirty: Bool { task != original || !adding.trimmingCharacters(in: .whitespaces).isEmpty }

    @ViewBuilder private var items: some View {
        ForEach(task.items ?? []) { item in
            HandRow {
                TextField("Item", text: Binding(
                    get: { item.text },
                    set: { new in if let i = task.items?.firstIndex(where: { $0.id == item.id }) { task.items![i].text = new } }))
                    .foregroundStyle(item.done ? .secondary : .primary)
            } target: {
                CheckButton(label: item.text, done: item.done, color: .prumo) { tick(item) }
            }
        }
        .onDelete { task.items?.remove(atOffsets: $0) }
        TextField("Adicionar item", text: $adding)
            .focused($typingItem).submitLabel(.next).frame(minHeight: 44)
            .onSubmit { if addItem() { typingItem = true } }
    }

    @discardableResult private func addItem() -> Bool {
        let text = adding.trimmingCharacters(in: .whitespaces)
        adding = ""
        guard !text.isEmpty else { return false }
        task.items = (task.items ?? []) + [TaskItem(text: text)]
        return true
    }

    /// Marcar vale na hora, sem Salvar: é o que se faz no meio do mercado.
    private func tick(_ item: TaskItem) {
        task.setItem(item.id, done: !item.done)
        original.setItem(item.id, done: !item.done)
        store.apply { d, _, _ in d.setItem(item.id, of: task.id, done: !item.done) }
    }

    private func save() {
        addItem()
        let task = self.task.tidy
        store.apply { d, _, _ in
            guard let i = d.tasks.firstIndex(where: { $0.id == task.id }) else { return }
            // Concluir em outro aparelho, nesse meio-tempo, continua valendo.
            let done = d.tasks[i].doneAt
            d.tasks[i] = task
            d.tasks[i].doneAt = done
        }
    }
}
