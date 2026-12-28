import RotinaCore
import SwiftUI

struct RoutineView: View {
    @Environment(Store.self) private var store
    @State private var weekday = DayClock().weekday(DayClock().key(for: Date()))
    @State private var editing: RoutineBlock?

    static let order = [2, 3, 4, 5, 6, 7, 1]
    static func short(_ wd: Int) -> String { ["", "Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"][wd] }

    var body: some View {
        let list = store.data.blocks.filter { $0.weekdays.contains(weekday) }
            .sorted { DayClock.order($0.startMinute) < DayClock.order($1.startMinute) }
        NavigationStack {
            List {
                Section {
                    ForEach(list) { b in
                        Button { editing = b } label: {
                            HStack(spacing: 12) {
                                CategoryBadge(category: b.category)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(b.title).font(.body.weight(.semibold)).foregroundStyle(Color.primary)
                                    Text("\(hhmm(b.startMinute)) · \(b.durationMinutes) min\(b.isActive ? "" : " · pausado")")
                                        .font(.subheadline).foregroundStyle(.secondary)
                                }
                                Spacer()
                                if b.reminderLead != nil { Image(systemName: "bell.fill").foregroundStyle(.tertiary).accessibilityLabel("Com lembrete") }
                            }
                            .opacity(b.isActive ? 1 : 0.5)
                        }
                    }
                } footer: { if !list.isEmpty { Text("A rotina se repete toda semana. Mudanças valem de hoje em diante e não alteram seu histórico.") } }
            }
            .overlay {
                if list.isEmpty { ContentUnavailableView("Dia livre", systemImage: "calendar", description: Text("Adicione um bloco aqui embaixo.")) }
            }
            .navigationTitle("Rotina da semana")
            .navigationBarTitleDisplayMode(.inline)
            .safeAreaInset(edge: .bottom, spacing: 0) {
                VStack(spacing: 10) {
                    WeekdayChips(isOn: { $0 == weekday }) { weekday = $0 }
                    Button {
                        editing = RoutineBlock(title: "", category: .estudo, weekdays: [weekday], startMinute: 480, durationMinutes: 50)
                    } label: { Label("Novo bloco", systemImage: "plus") }
                        .buttonStyle(BigButtonStyle(color: .indigo))
                }
                .padding(.horizontal, 16).padding(.vertical, 10).background(.bar)
            }
        }
        .sheet(item: $editing) { BlockEditor(block: $0) }
    }
}

struct WeekdayChips: View {
    var isOn: (Int) -> Bool
    var tap: (Int) -> Void
    var body: some View {
        HStack(spacing: 6) {
            ForEach(RoutineView.order, id: \.self) { wd in
                Button { tap(wd) } label: {
                    Text(RoutineView.short(wd)).font(.footnote.weight(.semibold))
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .foregroundStyle(isOn(wd) ? Color.white : Color.primary)
                        .background(isOn(wd) ? AnyShapeStyle(Color.indigo) : AnyShapeStyle(Color(.tertiarySystemFill)), in: .rect(cornerRadius: 12))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isOn(wd) ? .isSelected : [])
            }
        }
    }
}

struct BlockEditor: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State var block: RoutineBlock
    @State private var stepsText = ""
    @State private var confirmDelete = false

    private var exists: Bool { store.data.blocks.contains { $0.id == block.id } }

    var body: some View {
        Form {
            Section {
                TextField("Nome", text: $block.title)
                Picker("Tipo", selection: $block.category) {
                    ForEach(RotinaCore.Category.allCases, id: \.self) { Label($0.label, systemImage: $0.icon).tag($0) }
                }
            }
            Section("Quando") {
                WeekdayChips(isOn: { block.weekdays.contains($0) }) {
                    if block.weekdays.remove($0) == nil { block.weekdays.insert($0) }
                }
                MinutePicker(title: "Início", minute: $block.startMinute)
                Stepper("Duração: \(block.durationMinutes) min", value: $block.durationMinutes, in: 5...480, step: 5)
                Picker("Lembrete", selection: $block.reminderLead) {
                    Text("Sem lembrete").tag(Int?.none)
                    Text("Na hora").tag(Int?.some(0))
                    ForEach([5, 10, 15, 30, 60], id: \.self) { Text("\($0) min antes").tag(Int?.some($0)) }
                }
            }
            Section {
                TextField("Um item por linha", text: $stepsText, axis: .vertical).lineLimit(3...10)
            } header: { Text(block.category == .treino ? "Exercícios" : "Passos") }
            if exists {
                Section {
                    Toggle("Ativo", isOn: $block.isActive)
                    Button("Apagar bloco", role: .destructive) { confirmDelete = true }
                }
            }
        }
        .onAppear { stepsText = block.steps.joined(separator: "\n") }
        .safeAreaInset(edge: .bottom) {
            ThumbBar {
                Button("Salvar", action: save)
                    .buttonStyle(BigButtonStyle(color: block.category.color))
                    .disabled(block.title.trimmingCharacters(in: .whitespaces).isEmpty || block.weekdays.isEmpty)
            }
        }
        .confirmationDialog("Apagar este bloco de todos os dias?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Apagar", role: .destructive) {
                store.apply { d, _, _ in d.blocks.removeAll { $0.id == block.id } }
                dismiss()
            }
        }
        .fontDesign(.rounded)
        .presentationDragIndicator(.visible)
    }

    private func save() {
        var b = block
        b.title = b.title.trimmingCharacters(in: .whitespaces)
        b.steps = stepsText.split(separator: "\n").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        store.apply { d, _, _ in
            if let i = d.blocks.firstIndex(where: { $0.id == b.id }) { d.blocks[i] = b } else { d.blocks.append(b) }
        }
        dismiss()
    }
}
