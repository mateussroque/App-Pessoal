import RotinaCore
import SwiftUI

/// Lista de atividades. Com `selection`, escolhe a do bloco; sem, só organiza as criadas.
struct ActivitiesView: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    var selection: Binding<RotinaCore.Category>?
    @State private var editing: RotinaCore.Category?

    var body: some View {
        List {
            if let selection {
                Section { ForEach(RotinaCore.Category.builtIn) { choice($0, selection) } }
            }
            Section {
                ForEach(store.data.activities) { a in
                    Group {
                        if let selection { choice(a, selection) } else { Button { editing = a } label: { row(a) } }
                    }
                    .swipeActions {
                        Button("Apagar", role: .destructive) { store.apply { d, _, _ in d.deleteActivity(a.id) } }
                        Button("Editar") { editing = a }.tint(.prumo)
                    }
                }
                Button("Nova atividade", systemImage: "plus") { editing = RotinaCore.Category(label: "") }
            } header: {
                Text("Criadas por você")
            } footer: {
                Text("Deslize para o lado para editar ou apagar. Apagar tira da lista, sem mexer nos blocos da rotina.")
            }
        }
        .navigationTitle(selection == nil ? "Minhas atividades" : "Atividade")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(item: $editing) { a in
            ActivityEditor(activity: a) { new in
                store.apply { d, _, _ in d.saveActivity(new) }
                // A recém-criada já fica escolhida.
                if let selection, selection.wrappedValue.id == new.id || a.label.isEmpty { selection.wrappedValue = new }
            }
        }
    }

    private func choice(_ a: RotinaCore.Category, _ selection: Binding<RotinaCore.Category>) -> some View {
        Button { selection.wrappedValue = a; dismiss() } label: {
            HStack {
                row(a)
                Spacer()
                if selection.wrappedValue.id == a.id { Image(systemName: "checkmark").fontWeight(.semibold).foregroundStyle(.tint) }
            }
        }
        .accessibilityAddTraits(selection.wrappedValue.id == a.id ? .isSelected : [])
    }

    private func row(_ a: RotinaCore.Category) -> some View {
        HStack(spacing: 12) {
            CategoryIcon(category: a)
            VStack(alignment: .leading, spacing: 2) {
                Text(a.label).foregroundStyle(Color.primary)
                Text(a.hasTimer ? "Com timer" : "Só marcar").font(.subheadline).foregroundStyle(Color.secondary)
            }
        }
    }
}

struct ActivityEditor: View {
    @Environment(\.dismiss) private var dismiss
    @State private var activity: RotinaCore.Category
    @FocusState private var naming: Bool
    private let original: RotinaCore.Category
    private let onSave: (RotinaCore.Category) -> Void

    init(activity: RotinaCore.Category, onSave: @escaping (RotinaCore.Category) -> Void) {
        original = activity
        self.onSave = onSave
        _activity = State(initialValue: activity)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack(spacing: 12) {
                        CategoryIcon(category: activity)
                        TextField("Nome da atividade", text: $activity.label).focused($naming)
                    }
                    Toggle("Usar timer", isOn: $activity.hasTimer)
                } footer: { Text(activity.hasTimer ? "Você inicia, e o tempo aparece na Ilha." : "Você só marca quando fizer.") }
                Section("Cor") {
                    grid(RotinaCore.Category.colors, \.color) { key, on in
                        Circle().fill(RotinaCore.Category.tints[key] ?? .purple).frame(width: 32, height: 32)
                            .overlay { if on { Image(systemName: "checkmark").font(.footnote.bold()).foregroundStyle(.white) } }
                    }
                }
                Section("Ícone") {
                    grid(RotinaCore.Category.icons, \.icon) { key, on in
                        Image(systemName: RotinaCore.Category.symbols[key] ?? "star.fill").font(.title3)
                            .foregroundStyle(on ? AnyShapeStyle(.white) : AnyShapeStyle(.secondary))
                            .frame(width: 42, height: 42)
                            .background(on ? AnyShapeStyle(activity.tint) : AnyShapeStyle(.quaternary), in: .circle)
                    }
                }
            }
            .navigationTitle(original.label.isEmpty ? "Nova atividade" : "Editar atividade")
            .navigationBarTitleDisplayMode(.inline)
            .bottomActions {
                SaveBar(dirty: activity != original, canSave: !name.isEmpty) {
                    var a = activity
                    a.label = name
                    onSave(a)
                    dismiss()
                }
            }
        }
        .interactiveDismissDisabled(activity != original)
        .onAppear { naming = original.label.isEmpty }
        .presentationDragIndicator(.visible)
    }

    private var name: String { activity.label.trimmingCharacters(in: .whitespaces) }

    private func grid<Item: View>(_ keys: [String], _ path: WritableKeyPath<RotinaCore.Category, String>,
                                  @ViewBuilder _ item: @escaping (String, Bool) -> Item) -> some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 48))], spacing: 8) {
            ForEach(keys, id: \.self) { key in
                let on = activity[keyPath: path] == key
                Button { activity[keyPath: path] = key } label: { item(key, on).frame(width: 48, height: 48).contentShape(.rect) }
                    .buttonStyle(.plain)
                    .accessibilityLabel(RotinaCore.Category.spoken(key))
                    .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(.vertical, 4)
    }
}
