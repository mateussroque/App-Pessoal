import RotinaCore
import SwiftUI

/// Tudo o que dá para fazer com um bloco num dia: começar, adiar, pular.
/// Abre ao tocar no bloco, com as ações na altura do polegar.
struct BlockSheet: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var picking = false
    @State private var minute = 0
    /// O novo horário encosta no que vem depois: pergunta se o resto vai junto.
    @State private var crowding: Crowding?
    private struct Crowding { var minute: Int; var others: [Shift] }
    var id: UUID
    var day: DayKey

    private var isToday: Bool { day == store.today }

    var body: some View {
        if let b = store.data.blocks(on: day, store.clock).first(where: { $0.id == id }) {
            let status = store.data.status(id, on: day)
            ScrollView {
                VStack(spacing: 20) {
                    header(b, status)
                    if status == nil { later(b); outcomes(b) }
                    Button("Editar na rotina", systemImage: "calendar") { edit() }.padding(.top, 4)
                }
                .padding(.horizontal, 20).padding(.top, 32).padding(.bottom, 12)
            }
            .scrollBounceBehavior(.basedOnSize)
            .bottomActions { main(b, status) }
            .presentationDetents(typeSize.isAccessibilitySize || picking ? [.large] : [moved(b) && status == nil ? .fraction(0.62) : .medium, .large])
            .solidSheet()
            .presentationDragIndicator(.visible)
            .confirmationDialog(crowding.map { $0.others.count == 1 ? "\($0.others[0].block.title) vem logo depois" : "\($0.others.count) blocos vêm logo depois" } ?? "",
                                isPresented: Binding(get: { crowding != nil }, set: { if !$0 { crowding = nil } }), titleVisibility: .visible, presenting: crowding) { c in
                Button("Empurrar também") { move(c.minute, c.others) }
                Button("Mudar só este") { move(c.minute) }
                Button("Cancelar", role: .cancel) {}
            } message: { c in Text("Com \(b.title) às \(hhmm(c.minute)), dá para empurrar o que vem depois, só neste dia:\n\(shiftsText(c.others))") }
        }
    }

    private func header(_ b: RoutineBlock, _ status: BlockStatus?) -> some View {
        HStack(spacing: 12) {
            CategoryIcon(category: b.category)
            VStack(alignment: .leading, spacing: 2) {
                Text(b.title).font(.title2.bold())
                Text(status?.label ?? "\(isToday ? "" : "Amanhã, ")\(hhmm(b.startMinute)) – \(hhmm((b.startMinute + b.durationMinutes) % 1440))")
                    .foregroundStyle(.secondary).monospacedDigit()
            }
            Spacer(minLength: 0)
        }
        .accessibilityElement(children: .combine)
    }

    private var original: Int? { store.data.blocks.first { $0.id == id }?.startMinute }
    /// Já mudou de horário neste dia: a folha tem uma opção a mais, "Voltar para".
    private func moved(_ b: RoutineBlock) -> Bool { original != nil && original != b.startMinute }

    private func later(_ b: RoutineBlock) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(isToday ? "Mais tarde, só hoje" : "Outro horário, só amanhã").font(.subheadline).foregroundStyle(.secondary)
            row {
                option("+30 min") { postpone(30) }
                option("+1 h") { postpone(60) }
                option("Horário") { minute = b.startMinute; withAnimation { picking.toggle() } }
            }
            if picking {
                DatePicker("Novo horário", selection: minuteDate($minute), displayedComponents: .hourAndMinute)
                    .datePickerStyle(.wheel).labelsHidden().frame(maxWidth: .infinity)
                option("Mudar para \(hhmm(minute))") { choose(minute) }
            }
            if let original, original != b.startMinute { option("Voltar para \(hhmm(original))") { move(nil) } }
        }
    }

    private func outcomes(_ b: RoutineBlock) -> some View {
        row {
            if b.category == .refeicao, isToday { option("Fora do plano") { set(.offPlan) } }
            option(isToday ? "Pular hoje" : "Pular amanhã") { set(.skipped) }
            if b.category.hasTimer, isToday { option("Já fiz") { set(.done) } }
        }
    }

    @ViewBuilder private func main(_ b: RoutineBlock, _ status: BlockStatus?) -> some View {
        if status != nil {
            Button { set(nil) } label: { WideLabel(text: "Desmarcar", icon: "arrow.uturn.backward") }.primaryAction()
        } else if !isToday {
            Button { dismiss() } label: { WideLabel(text: "Pronto") }.primaryAction()
        } else if b.category.hasTimer {
            Button {
                store.apply { d, now, clock in d.startSession(block: b, now, clock) }
                FocusMode.shared.follow()
                router.sheet = .focus
            } label: { WideLabel(text: "Iniciar timer", icon: "play.fill") }.primaryAction()
        } else {
            Button { set(.done) } label: { WideLabel(text: "Feito", icon: "checkmark") }.primaryAction()
        }
    }

    // Conteúdo, não navegação: botões comuns, sem vidro.
    private func option(_ text: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Text(text).lineLimit(1).minimumScaleFactor(0.8).frame(maxWidth: .infinity, minHeight: 28) }
            .buttonStyle(.bordered).buttonBorderShape(.capsule).controlSize(.large)
    }

    private func row<C: View>(@ViewBuilder _ content: () -> C) -> some View {
        let layout = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(spacing: 10)) : AnyLayout(HStackLayout(spacing: 10))
        return layout { content() }
    }

    private func postpone(_ m: Int) {
        if let m = store.data.postponed(id, by: m, on: day, Date(), store.clock) { choose(m) }
    }
    private func choose(_ m: Int) {
        let others = store.data.pushed(by: id, to: m, on: day, store.clock)
        if others.isEmpty { move(m) } else { crowding = Crowding(minute: m, others: others) }
    }
    private func move(_ m: Int?, _ others: [Shift] = []) {
        store.apply { d, _, _ in d.move(id, to: m, on: day); d.move(others, on: day) }
        dismiss()
    }
    private func set(_ s: BlockStatus?) {
        if s == .done { Task { await Actions.complete(id) } } else { store.apply { d, _, _ in d.setStatus(id, s, on: day) } }
        dismiss()
    }
    private func edit() {
        guard let b = store.data.blocks.first(where: { $0.id == id }) else { return }
        router.sheet = .edit(b, weekday: store.clock.weekday(day))
    }
}

extension BlockStatus {
    var label: String {
        switch self {
        case .done: "Feito"
        case .offPlan: "Fora do plano"
        case .skipped: "Pulado"
        }
    }
}
