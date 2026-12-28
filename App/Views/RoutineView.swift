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
                if !list.isEmpty {
                    Section {
                        ForEach(list) { b in
                            Button { editing = b } label: { row(b) }
                                .swipeActions {
                                    Button(b.isActive ? "Desativar" : "Ativar") {
                                        store.apply { d, _, _ in if let i = d.blocks.firstIndex(where: { $0.id == b.id }) { d.blocks[i].isActive.toggle() } }
                                    }.tint(.gray)
                                }
                        }
                    } footer: { Text("Repete toda semana. Mudanças valem de hoje em diante.") }
                }
            }
            .overlay {
                if list.isEmpty { ContentUnavailableView("Dia livre", systemImage: "calendar", description: Text("Toque em + para adicionar um bloco.")) }
            }
            .navigationTitle("Rotina")
            .bottomActions {
                VStack(spacing: 12) {
                    AddButton(label: "Novo bloco") {
                        editing = RoutineBlock(title: "", category: .estudo, weekdays: [weekday], startMinute: 480, durationMinutes: 50, createdAt: Date())
                    }
                    Picker("Dia da semana", selection: $weekday) { ForEach(Self.order, id: \.self) { Text(Self.short($0)).tag($0) } }
                        .pickerStyle(.segmented).controlSize(.large)
                }
            }
            .nowBarInset()
        }
        .sheet(item: $editing) { BlockEditor(block: $0) }
    }

    private func row(_ b: RoutineBlock) -> some View {
        HStack(spacing: 12) {
            CategoryIcon(category: b.category)
            VStack(alignment: .leading, spacing: 2) {
                Text(b.title).foregroundStyle(Color.primary)
                Text(b.isActive ? "\(b.durationMinutes) min" : "Desativado").font(.subheadline).foregroundStyle(Color.secondary)
            }
            Spacer()
            Text(hhmm(b.startMinute)).foregroundStyle(Color.secondary).monospacedDigit()
        }
        .opacity(b.isActive ? 1 : 0.5)
    }
}

struct WeekdayChips: View {
    @Binding var selection: Set<Int>
    var body: some View {
        HStack(spacing: 4) {
            ForEach(RoutineView.order, id: \.self) { wd in
                let on = selection.contains(wd)
                Button { if selection.remove(wd) == nil { selection.insert(wd) } } label: {
                    Text(RoutineView.short(wd).prefix(1)).font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .foregroundStyle(on ? Color.white : Color.primary)
                        .background { Circle().fill(on ? AnyShapeStyle(.tint) : AnyShapeStyle(.quaternary)) }
                }
                .buttonStyle(.plain)
                .accessibilityLabel(RoutineView.short(wd))
                .accessibilityAddTraits(on ? .isSelected : [])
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
    @FocusState private var naming: Bool

    private var exists: Bool { store.data.blocks.contains { $0.id == block.id } }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Nome", text: $block.title).focused($naming)
                    Picker("Tipo", selection: $block.category) {
                        ForEach(RotinaCore.Category.allCases, id: \.self) { Label($0.label, systemImage: $0.icon).tag($0) }
                    }
                }
                Section {
                    WeekdayChips(selection: $block.weekdays)
                    MinutePicker(title: "Início", minute: $block.startMinute)
                    Stepper("\(block.durationMinutes) minutos", value: $block.durationMinutes, in: 5...480, step: 5)
                    Picker("Lembrete", selection: $block.reminderLead) {
                        Text("Nenhum").tag(Int?.none)
                        Text("Na hora").tag(Int?.some(0))
                        ForEach([5, 10, 15, 30, 60], id: \.self) { Text("\($0) min antes").tag(Int?.some($0)) }
                    }
                }
                if block.category.hasTimer {
                    Section {
                        TextField(block.category == .treino ? "Supino 4x10\nRemada 4x10" : "Um item por linha", text: $stepsText, axis: .vertical).lineLimit(3...10)
                    } header: { Text(block.category == .treino ? "Exercícios" : "Passos") } footer: { Text("Um por linha. Aparecem para marcar durante o timer.") }
                }
                if exists {
                    Section {
                        Button("Apagar bloco", role: .destructive) { confirmDelete = true }
                            .confirmationDialog("Apagar este bloco de todos os dias?", isPresented: $confirmDelete, titleVisibility: .visible) {
                                Button("Apagar", role: .destructive) {
                                    store.apply { d, _, _ in d.blocks.removeAll { $0.id == block.id } }
                                    dismiss()
                                }
                            }
                    }
                }
            }
            .navigationTitle(exists ? "Editar bloco" : "Novo bloco")
            .navigationBarTitleDisplayMode(.inline)
            .bottomActions {
                Button(action: save) { WideLabel(text: "Salvar") }
                    .primaryAction()
                    .disabled(block.title.trimmingCharacters(in: .whitespaces).isEmpty || block.weekdays.isEmpty)
            }
        }
        .onAppear { stepsText = block.steps.joined(separator: "\n"); naming = !exists }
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
