import RotinaCore
import SwiftUI

struct RoutineView: View {
    @Environment(Store.self) private var store
    @State private var weekday = DayClock().weekday(DayClock().key(for: Date()))
    @State private var editing: RoutineBlock?

    static let order = [2, 3, 4, 5, 6, 7, 1]
    /// "Só às terças", "Só aos sábados"
    static func only(_ wd: Int) -> String {
        ["", "Só aos domingos", "Só às segundas", "Só às terças", "Só às quartas", "Só às quintas", "Só às sextas", "Só aos sábados"][wd]
    }
    static func short(_ wd: Int) -> String { ["", "Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"][wd] }

    var body: some View {
        let list = store.data.blocks.filter { $0.weekdays.contains(weekday) }
        let plan = DaySlot.plan(list, wake: store.data.settings.wakeMinute, sleep: store.data.settings.sleepMinute)
        NavigationStack {
            List {
                if !list.isEmpty {
                    Section {
                        ForEach(plan, id: \.key) { slot in
                            switch slot {
                            case .block(let b, let during):
                                Button { editing = b } label: { SlotRow(slot: slot) }
                                    .padding(.leading, during == nil ? 0 : 24) // o que acontece dentro de outra coisa entra um pouco
                                    .swipeActions {
                                        Button(b.isActive ? "Desativar" : "Ativar") {
                                            store.apply { d, _, _ in if let i = d.blocks.firstIndex(where: { $0.id == b.id }) { d.blocks[i].isActive.toggle() } }
                                        }.tint(.gray)
                                    }
                            case .free(let start, let minutes):
                                Button { editing = newBlock(at: start, minutes: min(50, minutes)) } label: { SlotRow(slot: slot) }
                                    .accessibilityHint("Adiciona um bloco nesse horário")
                            }
                        }
                    } footer: { Text("Repete toda semana. Ao editar, você escolhe se muda só este dia. Para adiar uma vez, toque no bloco em Hoje.") }
                }
            }
            .overlay {
                if list.isEmpty { ContentUnavailableView("Dia livre", systemImage: "calendar", description: Text("Toque em + para adicionar um bloco.")) }
            }
            .navigationTitle("Rotina")
            .bottomActions {
                VStack(spacing: 12) {
                    AddButton(label: "Novo bloco", other: ("mic.fill", "Mudar falando", { Router.shared.telling = true; Router.shared.reviewing = true })) {
                        editing = newBlock(at: 480, minutes: 50)
                    }
                    Picker("Dia da semana", selection: $weekday) { ForEach(Self.order, id: \.self) { Text(Self.short($0)).tag($0) } }
                        .pickerStyle(.segmented).controlSize(.large)
                }
            }
            .nowBarInset()
        }
        .sheet(item: $editing) { BlockEditor(block: $0, weekday: weekday) }
    }

    private func newBlock(at start: Int, minutes: Int) -> RoutineBlock {
        RoutineBlock(title: "", category: .estudo, weekdays: [weekday], startMinute: start, durationMinutes: minutes, createdAt: Date())
    }
}

extension DaySlot {
    var key: String {
        switch self {
        case .block(let b, _): b.id.uuidString
        case .free(let start, _): "livre-\(start)"
        }
    }
}

/// Uma linha do dia: o bloco, ou o espaço livre entre dois.
struct SlotRow: View {
    var slot: DaySlot
    var body: some View {
        switch slot {
        case .block(let b, let during):
            HStack(spacing: 12) {
                CategoryIcon(category: b.category)
                VStack(alignment: .leading, spacing: 2) {
                    Text(b.title).foregroundStyle(Color.primary)
                    Text(b.isActive ? durationText(b.durationMinutes) + (during.map { " · junto com \($0)" } ?? "") : "Desativado")
                        .font(.subheadline).foregroundStyle(Color.secondary)
                }
                Spacer()
                Text(hhmm(b.startMinute)).foregroundStyle(Color.secondary).monospacedDigit()
            }
            .opacity(b.isActive ? 1 : 0.5)
        case .free(let start, let minutes):
            HStack(spacing: 12) {
                Image(systemName: "plus").font(.footnote.weight(.semibold)).frame(width: 34)
                Text("Livre por \(durationText(minutes))")
                Spacer()
                Text(hhmm(start)).monospacedDigit()
            }
            .font(.subheadline).foregroundStyle(Color.secondary)
        }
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
    @State private var block: RoutineBlock
    @State private var stepsText: String
    @State private var confirmDelete = false
    @State private var askScope = false
    private let original: RoutineBlock
    private let weekday: Int
    @FocusState private var naming: Bool

    init(block: RoutineBlock, weekday: Int) {
        original = block
        self.weekday = weekday
        _block = State(initialValue: block)
        _stepsText = State(initialValue: block.steps.joined(separator: "\n"))
    }

    private var edited: RoutineBlock {
        var b = block
        b.title = b.title.trimmingCharacters(in: .whitespaces)
        b.steps = stepsText.split(separator: "\n").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        return b
    }

    /// Só pergunta "este dia ou todos" quando o bloco repete e os dias não foram mexidos.
    private var repeats: Bool { original.weekdays.count > 1 && original.weekdays.contains(weekday) }

    private var exists: Bool { store.data.blocks.contains { $0.id == block.id } }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Nome", text: $block.title).focused($naming)
                    NavigationLink { ActivitiesView(selection: $block.category) } label: {
                        // Um Label dentro de LabeledContent estica a linha no iOS 26.
                        HStack(spacing: 8) {
                            Text("Atividade")
                            Spacer()
                            Image(systemName: block.category.symbol).foregroundStyle(block.category.tint).accessibilityHidden(true)
                            Text(block.category.label).foregroundStyle(.secondary)
                        }
                    }
                }
                Section {
                    WeekdayChips(selection: $block.weekdays)
                    MinutePicker(title: "Início", minute: $block.startMinute)
                    MinutePicker(title: "Fim", minute: $block.endMinute)
                    Stepper("Duração: \(durationText(block.durationMinutes))", value: $block.durationMinutes, in: 5...1435, step: 5)
                    Picker("Lembrete", selection: $block.reminderLead) {
                        Text("Nenhum").tag(Int?.none)
                        Text("Na hora").tag(Int?.some(0))
                        ForEach([5, 10, 15, 30, 60], id: \.self) { Text("\($0) min antes").tag(Int?.some($0)) }
                    }
                }
                if block.category.hasTimer {
                    Section {
                        TextField(block.category == .treino ? "Aquecer 5 min\nSupino 4x10" : "Um item por linha", text: $stepsText, axis: .vertical).lineLimit(3...10)
                    } header: { Text(block.category == .treino ? "Exercícios" : "Passos") } footer: { Text("Um por linha. Aparecem para marcar durante o timer. Com o tempo no texto, como “Alongar 5 min”, o passo avisa quando acaba e passa ao próximo.") }
                }
                if exists {
                    Section {
                        Button("Apagar bloco", role: .destructive) { confirmDelete = true }
                            .confirmationDialog("Apagar este bloco?", isPresented: $confirmDelete, titleVisibility: .visible) {
                                if repeats { Button(RoutineView.only(weekday), role: .destructive) { delete(weekday) } }
                                Button(repeats ? "Todos os dias" : "Apagar", role: .destructive) { delete(nil) }
                            }
                    }
                }
            }
            // Escolheu a atividade antes de escrever: o nome dela já serve.
            .onChange(of: block.category) { old, new in if block.title.isEmpty || block.title == old.label { block.title = new.label } }
            .navigationTitle(exists ? "Editar bloco" : "Novo bloco")
            .navigationBarTitleDisplayMode(.inline)
            .bottomActions {
                SaveBar(dirty: edited != original, canSave: !edited.title.isEmpty && !block.weekdays.isEmpty) {
                    if exists, repeats, edited != original, block.weekdays == original.weekdays { askScope = true } else { save(nil) }
                }
                .confirmationDialog("Aplicar a mudança", isPresented: $askScope, titleVisibility: .visible) {
                    Button(RoutineView.only(weekday)) { save(weekday) }
                    Button("Todos os dias deste bloco") { save(nil) }
                }
            }
        }
        .interactiveDismissDisabled(edited != original)
        .onAppear { naming = !exists }
        .presentationDragIndicator(.visible)
    }

    private func save(_ onlyOn: Int?) {
        let b = edited
        store.apply { d, now, clock in d.saveBlock(b, onlyOn: onlyOn, now, clock) }
        dismiss()
    }

    private func delete(_ onlyOn: Int?) {
        store.apply { d, _, _ in d.deleteBlock(original.id, onlyOn: onlyOn) }
        dismiss()
    }
}
