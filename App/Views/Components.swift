import RotinaCore
import SwiftUI
import UniformTypeIdentifiers

// MARK: Botões do sistema (Liquid Glass no iOS 26, equivalentes nos anteriores)

extension View {
    /// Ação principal da tela. Uma por contexto.
    @ViewBuilder func primaryAction() -> some View {
        if #available(iOS 26, *) {
            buttonStyle(.glassProminent).buttonBorderShape(.capsule).controlSize(.large).tint(.prumoFill)
        } else {
            buttonStyle(.borderedProminent).buttonBorderShape(.capsule).controlSize(.large).tint(.prumoFill)
        }
    }

    @ViewBuilder func secondaryAction() -> some View {
        if #available(iOS 26, *) {
            buttonStyle(.glass).buttonBorderShape(.capsule).controlSize(.large)
        } else {
            buttonStyle(.bordered).buttonBorderShape(.capsule).controlSize(.large)
        }
    }

    /// Ações presas à base, sobre o conteúdo, com o desfoque de borda do sistema.
    @ViewBuilder func bottomActions<C: View>(@ViewBuilder _ content: @escaping () -> C) -> some View {
        if #available(iOS 26, *) {
            safeAreaBar(edge: .bottom) { content().padding(.horizontal, 20).padding(.vertical, 12) }
                .scrollEdgeEffectStyle(.soft, for: .bottom)
        } else {
            safeAreaInset(edge: .bottom, spacing: 0) { content().padding(.horizontal, 20).padding(.vertical, 12).background(.bar) }
        }
    }
}

/// Agrupa botões de vidro vizinhos, para o sistema tratá-los como um material só.
struct GlassGroup<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        if #available(iOS 26, *) { GlassEffectContainer(spacing: 12) { content } } else { content }
    }
}

struct WideLabel: View {
    var text: String
    var icon: String?
    var body: some View {
        Group {
            if let icon { Label(text, systemImage: icon) } else { Text(text) }
        }
        .font(.headline)
        .lineLimit(1)
        .minimumScaleFactor(0.7)
        .frame(maxWidth: .infinity, minHeight: 32)
    }
}

/// Botão "+" flutuante, do lado da mão que a pessoa usa.
struct AddButton: View {
    @Environment(Store.self) private var store
    var label: String
    /// Um segundo jeito de adicionar, ao lado do "+".
    var other: (icon: String, label: String, action: () -> Void)?
    var action: () -> Void
    var body: some View {
        HStack(spacing: 12) {
            if !store.data.settings.leftHanded { Spacer(); second }
            Button(action: action) {
                Image(systemName: "plus").font(.title2.weight(.semibold)).frame(width: 36, height: 36)
            }
            .primaryAction()
            .buttonBorderShape(.circle)
            .accessibilityLabel(label)
            if store.data.settings.leftHanded { second; Spacer() }
        }
    }

    @ViewBuilder private var second: some View {
        if let other {
            Button(action: other.action) { Image(systemName: other.icon).font(.title3.weight(.semibold)).frame(width: 36, height: 36) }
                .secondaryAction().buttonBorderShape(.circle).accessibilityLabel(other.label)
        }
    }
}

/// "Tarefa apagada · Desfazer", na altura do polegar. Fica alguns segundos.
struct UndoPill: View {
    @Environment(Router.self) private var router
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOver
    var body: some View {
        if let undo = router.undo {
            Button { undo.action(); router.undo = nil } label: {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 8) { Text(undo.text).foregroundStyle(.primary); Text("Desfazer").fontWeight(.semibold) }
                    Text("Desfazer").fontWeight(.semibold)
                }
                .font(.subheadline).lineLimit(1).frame(minHeight: 28)
            }
            .secondaryAction()
            .accessibilityLabel("Desfazer: \(undo.text)")
            .transition(.opacity)
            .task(id: undo.id) {
                try? await Task.sleep(for: .seconds(voiceOver ? 30 : 8))
                if !Task.isCancelled, router.undo?.id == undo.id { withAnimation { router.undo = nil } }
            }
        }
    }
}

private struct UndoInset: ViewModifier {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    func body(content: Content) -> some View {
        content.safeAreaInset(edge: .bottom, alignment: store.data.settings.leftHanded ? .leading : .trailing, spacing: 0) {
            UndoPill().padding(.horizontal, 20).padding(.bottom, router.undo == nil ? 0 : 12)
        }
    }
}

extension View {
    /// Lugar do "Desfazer" nas telas sem botão "+".
    func undoInset() -> some View { modifier(UndoInset()) }
}

// MARK: Peças

struct Ring: View {
    var value: Double
    var color: Color
    var width: CGFloat = 7
    var body: some View {
        ZStack {
            Circle().stroke(color.opacity(0.2), lineWidth: width)
            Circle().trim(from: 0, to: min(1, max(0, value)))
                .stroke(color, style: .init(lineWidth: width, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .padding(width / 2)
        .animation(.snappy, value: value)
    }
}

struct CategoryIcon: View {
    @ScaledMetric(relativeTo: .body) private var size = 34
    var category: RotinaCore.Category
    var body: some View {
        Image(systemName: category.symbol)
            .font(.callout.weight(.semibold))
            .foregroundStyle(category.tint)
            .frame(width: size, height: size)
            .background(category.tint.opacity(0.15), in: .circle)
            .accessibilityHidden(true)
    }
}

/// Linha com o alvo de toque do lado da mão que a pessoa usa.
struct HandRow<Content: View, Target: View>: View {
    @Environment(Store.self) private var store
    @ViewBuilder var content: Content
    @ViewBuilder var target: Target
    var body: some View {
        HStack(spacing: 12) {
            if store.data.settings.leftHanded { target; content } else { content; target }
        }
    }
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
                .font(.title)
                .foregroundStyle(done ? AnyShapeStyle(color) : AnyShapeStyle(.tertiary))
                .contentTransition(.symbolEffect(.replace))
                .frame(minWidth: 48, minHeight: 48)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.success, trigger: done) { _, new in new }
        .accessibilityLabel(done ? "Desmarcar \(label)" : "Marcar \(label)")
    }
}

extension View {
    /// Fundo liso: no translúcido, a tela de trás vira manchas sob o texto da folha.
    func solidSheet() -> some View { presentationBackground(Color(.systemGroupedBackground)) }
}

/// Quantidades prontas num menu, em vez de vários toques no "+".
struct AmountPicker: View {
    var title: String
    @Binding var value: Int
    var options: [Int]
    var text: (Int) -> String
    var body: some View {
        HStack {
            Text(title)
            Spacer()
            Picker(title, selection: $value) {
                ForEach(Set(options + [value]).sorted(), id: \.self) { Text(text($0)).tag($0) }
            }
            .labelsHidden().pickerStyle(.menu)
        }
    }
    static func goal(_ value: Binding<Int>) -> Self {
        .init(title: "Meta de água", value: value, options: Array(stride(from: 1000, through: 5000, by: 500)), text: litros)
    }
    static func cup(_ value: Binding<Int>) -> Self {
        .init(title: "Meu copo", value: value, options: [150, 200, 250, 300, 350, 400, 500, 600, 750, 1000], text: { "\($0) ml" })
    }
}

struct MinutePicker: View {
    var title: String
    @Binding var minute: Int
    var body: some View { DatePicker(title, selection: minuteDate($minute), displayedComponents: .hourAndMinute) }
}

/// Liga minutos desde 00:00 a um seletor de hora.
func minuteDate(_ minute: Binding<Int>) -> Binding<Date> {
    Binding(
        get: { Calendar.current.date(bySettingHour: minute.wrappedValue / 60, minute: minute.wrappedValue % 60, second: 0, of: Date()) ?? Date() },
        set: {
            let c = Calendar.current.dateComponents([.hour, .minute], from: $0)
            minute.wrappedValue = (c.hour ?? 0) * 60 + (c.minute ?? 0)
        })
}

/// Fechar e Salvar ao alcance do polegar. Com algo alterado, fechar pergunta antes.
struct SaveBar: View {
    @Environment(\.dismiss) private var dismiss
    @State private var asking = false
    var dirty: Bool
    var canSave: Bool
    var save: () -> Void
    var body: some View {
        GlassGroup {
            HStack(spacing: 12) {
                Button { if dirty { asking = true } else { dismiss() } } label: { Image(systemName: "xmark").font(.headline).frame(width: 32, height: 32) }
                    .secondaryAction().buttonBorderShape(.circle).accessibilityLabel("Fechar")
                    .confirmationDialog("Descartar as alterações?", isPresented: $asking, titleVisibility: .visible) {
                        Button("Descartar", role: .destructive) { dismiss() }
                    }
                Button(action: save) { WideLabel(text: "Salvar") }.primaryAction().disabled(!canSave)
            }
        }
        .unsaved(dirty)
    }
}

extension View {
    /// Enquanto houver algo por salvar, um aviso ou a Ilha não trocam a folha.
    func unsaved(_ dirty: Bool) -> some View { modifier(Unsaved(dirty: dirty)) }
}

private struct Unsaved: ViewModifier {
    /// Um editor pode abrir outro: fechar o de cima não libera o de baixo.
    @State private var id = UUID()
    var dirty: Bool
    func body(content: Content) -> some View {
        content
            .onChange(of: dirty, initial: true) { _, new in
                if new { Router.shared.unsaved.insert(id) } else { Router.shared.unsaved.remove(id) }
            }
            .onDisappear { Router.shared.unsaved.remove(id) }
    }
}

/// Escolhe um arquivo, confirma e substitui os dados.
struct BackupImporter: ViewModifier {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @Binding var isPresented: Bool
    /// Uma cópia automática escolhida: segue o mesmo caminho do arquivo.
    @Binding var chosen: Data?
    @State private var pending: Data?
    @State private var message: String?

    init(isPresented: Binding<Bool>, chosen: Binding<Data?> = .constant(nil)) {
        _isPresented = isPresented
        _chosen = chosen
    }

    func body(content: Content) -> some View {
        content
            .onChange(of: chosen) { _, new in if let new { pending = new; chosen = nil } }
            .fileImporter(isPresented: $isPresented, allowedContentTypes: [.json]) { result in
                guard case .success(let url) = result else { return }
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                pending = try? Data(contentsOf: url)
                if pending == nil { message = "Não consegui abrir esse arquivo." }
            }
            .confirmationDialog("Substituir tudo pelo backup?", isPresented: Binding(get: { pending != nil }, set: { if !$0 { pending = nil } }),
                                titleVisibility: .visible, presenting: pending) { raw in
                Button("Substituir", role: .destructive) {
                    let before = try? store.exportData()
                    do {
                        try store.importData(raw)
                        router.offerUndo("Backup restaurado") { if let before { try? store.importData(before) } }
                    } catch { message = "Esse arquivo não é um backup válido." }
                }
            } message: { _ in Text("O que está no app agora será trocado. Dá para desfazer em seguida.") }
            .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) { Button("OK", role: .cancel) { message = nil } }
    }
}

let ptBR = Locale(identifier: "pt_BR")

extension String {
    var capitalizedFirst: String { prefix(1).uppercased() + dropFirst() }
}
