import RotinaCore
import SwiftUI

struct TasksView: View {
    @Environment(Store.self) private var store
    @State private var text = ""
    @State private var due = Due.hoje
    @FocusState private var typing: Bool

    enum Due: String, CaseIterable { case hoje = "Hoje", amanha = "Amanhã", semData = "Sem data" }

    var body: some View {
        let today = store.today
        let open = store.data.tasks.filter { $0.doneAt == nil }.sorted(by: AppData.taskOrder)
        let done = store.data.tasks.filter { $0.doneAt != nil }.sorted { $0.doneAt! > $1.doneAt! }
        NavigationStack {
            List {
                group("Atrasadas", open.filter { ($0.dueDay ?? "9999") < today })
                group("Hoje", open.filter { $0.dueDay == today })
                group("Próximas", open.filter { ($0.dueDay ?? "") > today })
                group("Sem data", open.filter { $0.dueDay == nil })
                group("Concluídas", Array(done.prefix(20)))
            }
            .overlay {
                if store.data.tasks.isEmpty {
                    ContentUnavailableView("Nenhuma tarefa", systemImage: "checklist", description: Text("Escreva a primeira aqui embaixo."))
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Tarefas")
            .navigationBarTitleDisplayMode(.inline)
            .safeAreaInset(edge: .bottom, spacing: 0) { composer }
        }
    }

    @ViewBuilder private func group(_ title: String, _ list: [WorkTask]) -> some View {
        if !list.isEmpty { Section(title) { ForEach(list) { TaskRow(task: $0) } } }
    }

    private var composer: some View {
        VStack(spacing: 8) {
            if typing {
                Picker("Prazo", selection: $due) { ForEach(Due.allCases, id: \.self) { Text($0.rawValue) } }
                    .pickerStyle(.segmented)
            }
            HStack(spacing: 10) {
                TextField("Nova tarefa", text: $text)
                    .focused($typing)
                    .submitLabel(.done)
                    .onSubmit(add)
                    .padding(.horizontal, 16)
                    .frame(minHeight: 52)
                    .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 16))
                Button(action: add) {
                    Image(systemName: "plus").font(.title3.bold()).foregroundStyle(.white)
                        .frame(width: 52, height: 52).background(Color.blue.gradient, in: .rect(cornerRadius: 16))
                }
                .accessibilityLabel("Adicionar tarefa")
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 10).background(.bar)
    }

    private func add() {
        guard !text.trimmingCharacters(in: .whitespaces).isEmpty else { typing = true; return }
        let title = text, choice = due
        store.apply { d, now, clock in
            let today = clock.key(for: now)
            d.addTask(title, due: choice == .hoje ? today : choice == .amanha ? clock.adding(1, to: today) : nil, now)
        }
        text = ""
    }
}

struct TaskRow: View {
    @Environment(Store.self) private var store
    @State private var editing = false
    var task: WorkTask

    var body: some View {
        HandRow {
            Button { editing = true } label: {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        if task.important { Image(systemName: "exclamationmark").foregroundStyle(.red).fontWeight(.bold).accessibilityLabel("Importante") }
                        Text(task.title).strikethrough(task.doneAt != nil)
                            .foregroundStyle(task.doneAt == nil ? .primary : .secondary)
                    }
                    if let when { Text(when).font(.subheadline).foregroundStyle(overdue ? .red : .secondary) }
                }
                .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
        } target: {
            CheckButton(label: task.title, done: task.doneAt != nil, color: .blue) {
                store.apply { d, now, _ in d.setTask(task.id, done: task.doneAt == nil, now) }
            }
        }
        .swipeActions(edge: .trailing) {
            Button("Apagar", role: .destructive) { store.apply { d, _, _ in d.tasks.removeAll { $0.id == task.id } } }
            if task.doneAt == nil {
                Button("Amanhã") {
                    store.apply { d, now, clock in
                        if let i = d.tasks.firstIndex(where: { $0.id == task.id }) { d.tasks[i].dueDay = clock.adding(1, to: clock.key(for: now)) }
                    }
                }.tint(.orange)
            }
        }
        .sheet(isPresented: $editing) { TaskEditor(task: task) }
    }

    private var overdue: Bool { task.doneAt == nil && (task.dueDay ?? "9999") < store.today }
    private var when: String? {
        guard let day = task.dueDay else { return nil }
        let name = day == store.today ? "Hoje" : day == store.clock.adding(1, to: store.today) ? "Amanhã"
            : store.clock.midnight(day).formatted(.dateTime.day().month(.abbreviated).locale(Locale(identifier: "pt_BR")))
        return task.dueMinute.map { "\(name), \(hhmm($0))" } ?? name
    }
}

struct TaskEditor: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State var task: WorkTask

    var body: some View {
        let clock = store.clock
        Form {
            TextField("Tarefa", text: $task.title, axis: .vertical)
            Toggle("Importante", isOn: $task.important)
            Toggle("Com data", isOn: Binding(
                get: { task.dueDay != nil },
                set: { task.dueDay = $0 ? store.today : nil; if !$0 { task.dueMinute = nil } }))
            if let day = task.dueDay {
                DatePicker("Data", selection: Binding(
                    get: { clock.midnight(day) },
                    set: { task.dueDay = clock.key(for: clock.calendar.date(bySettingHour: 12, minute: 0, second: 0, of: $0) ?? $0) }),
                    displayedComponents: .date)
                Toggle("Lembrar em um horário", isOn: Binding(
                    get: { task.dueMinute != nil }, set: { task.dueMinute = $0 ? 9 * 60 : nil }))
                if let m = task.dueMinute { MinutePicker(title: "Horário", minute: Binding(get: { m }, set: { task.dueMinute = $0 })) }
            }
        }
        .safeAreaInset(edge: .bottom) {
            ThumbBar {
                Button("Salvar") {
                    store.apply { d, _, _ in if let i = d.tasks.firstIndex(where: { $0.id == task.id }) { d.tasks[i] = task } }
                    dismiss()
                }
                .buttonStyle(BigButtonStyle(color: .blue))
                .disabled(task.title.trimmingCharacters(in: .whitespaces).isEmpty)
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}
