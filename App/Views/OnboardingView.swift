import RotinaCore
import SwiftUI

/// A conversa: o que faz parte do dia e, para cada coisa, quando é. Serve para começar e para rever depois.
struct OnboardingView: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    @State private var step: Step
    @State private var settings: Settings
    @State private var restoring = false
    /// Tudo o que dá para escolher; as criadas aqui entram no fim.
    @State private var options: [RoutineBlock]
    @State private var chosen: Set<String>
    /// Só o que a pessoa mudou. O resto segue o palpite, que acompanha a hora de acordar.
    @State private var answers: [String: [RoutineBlock]]
    @State private var editing: RotinaCore.Category?
    @State private var weekday = 2
    @State private var listener = Listener()
    @State private var guessed: [String] = []
    @Environment(\.scenePhase) private var phase

    private let review: Bool
    @State private var opened: AppData

    init(data: AppData) {
        review = data.onboarded
        _opened = State(initialValue: data)
        _step = State(initialValue: Router.shared.telling ? .tell : .choose)
        let topics = Starter.topics(data)
        _settings = State(initialValue: data.settings)
        _options = State(initialValue: topics.map { $0.blocks[0] })
        _chosen = State(initialValue: Set(topics.filter(\.chosen).map(\.title)))
        // O que já é da rotina não muda sozinho com a hora de acordar.
        _answers = State(initialValue: data.onboarded ? Dictionary(uniqueKeysWithValues: topics.filter(\.chosen).map { ($0.title, $0.blocks) }) : [:])
    }

    /// `tell` fica fora da sequência: quem conta o dia pula direto para a conferência.
    private enum Step: Hashable { case choose, tell, hours, topic(String), meals, review, permission }

    private var steps: [Step] {
        var out = [Step.choose, .hours]
        for o in options where chosen.contains(o.title) {
            if o.category != .refeicao { out.append(.topic(o.title)) } else if !out.contains(.meals) { out.append(.meals) }
        }
        return out + (review ? [.review] : [.review, .permission])
    }
    private var index: Int { steps.firstIndex(of: step) ?? 0 }
    private var isQuestion: Bool { if case .topic = step { true } else { step == .meals } }
    private var isLast: Bool { index == steps.count - 1 }

    private var spoken: Spoken {
        let s = Spoken(hearing: router.story, settings: store.data.settings)
        return review ? s.over(store.data.blocks) : s
    }

    var body: some View {
        @Bindable var router = router
        VStack(spacing: 0) {
            // O fio vai se aprumando conforme a rotina toma forma.
            PlumbView(pending: min(2, (steps.count - index) / 2)).scaleEffect(1.1).frame(width: 84, height: 97).padding(.top, 24)
            ScrollView { content.padding(.horizontal, 16).padding(.bottom, 12) }
                .id(step)
                .modifier(BottomAligned())
                .scrollBounceBehavior(.basedOnSize)
            if isQuestion {
                Button("Usar os palpites e revisar") { go(.review) }.font(.subheadline).frame(minHeight: 44)
            }
            HStack(spacing: 12) {
                if index > 0 {
                    round("chevron.left", "Voltar") { go(steps[index - 1]) }
                } else if step == .tell, !router.telling {
                    round("chevron.left", "Voltar") { go(.choose) }
                } else if review {
                    round("xmark", "Fechar", close)
                }
                if step == .tell {
                    TellActions(text: $router.story, spoken: spoken, listener: listener, done: told)
                } else {
                    Button(action: next) { WideLabel(text: !isLast ? "Continuar" : review ? "Salvar rotina" : "Começar") }
                        .primaryAction().disabled(!canContinue)
                }
            }
            .padding(.horizontal, 20).padding(.vertical, 12)
        }
        .onChange(of: phase) { _, now in if now == .background { listener.stop() } }
        .modifier(BackupImporter(isPresented: $restoring))
        .sheet(item: $editing) { a in
            ActivityEditor(activity: a) { new in if a.label.isEmpty { addOwn(new) } else { restyle(a, new) } }
        }
    }

    @ViewBuilder private var content: some View {
        switch step {
        case .choose: choose
        case .tell: TellView(text: Bindable(router).story, spoken: spoken, listener: listener)
        case .hours: hours
        case .topic(let name): topic(name)
        case .meals: meals
        case .review: summary
        case .permission: permission
        }
    }

    // MARK: Passos

    private var choose: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let problem = store.problem {
                Label(problem, systemImage: "exclamationmark.triangle.fill").font(.subheadline).foregroundStyle(.red)
            }
            title("O que entra na sua rotina?", "Marque tudo o que faz parte do seu dia. Depois pergunto os horários.")
            Button { go(.tell) } label: {
                HStack(spacing: 12) {
                    Image(systemName: "mic.fill").foregroundStyle(.tint).frame(width: 28)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Contar falando").font(.headline).foregroundStyle(Color.primary)
                        Text("Diga como é o seu dia e eu monto a rotina").font(.subheadline).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                    Image(systemName: "chevron.right").font(.footnote.bold()).foregroundStyle(.tertiary)
                }
                .multilineTextAlignment(.leading)
                .padding(14).frame(maxWidth: .infinity)
                .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 18))
            }
            .buttonStyle(.plain)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 8)], spacing: 8) {
                ForEach(options, id: \.title) { o in
                    let on = chosen.contains(o.title)
                    Button { if chosen.remove(o.title) == nil { chosen.insert(o.title) } } label: {
                        HStack(spacing: 10) {
                            CategoryIcon(category: o.category)
                            Text(o.title).font(.subheadline.weight(.semibold)).foregroundStyle(Color.primary).multilineTextAlignment(.leading)
                            Spacer(minLength: 0)
                            if on { Image(systemName: "checkmark.circle.fill").foregroundStyle(.tint) }
                        }
                        .padding(10).frame(maxWidth: .infinity, minHeight: 56)
                        .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 18))
                        .overlay { RoundedRectangle(cornerRadius: 18).strokeBorder(.tint, lineWidth: on ? 2 : 0) }
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
                Button { editing = RotinaCore.Category(label: "") } label: {
                    Label("Outra atividade", systemImage: "plus").font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity, minHeight: 56)
                        .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 18))
                }
            }
            if !review {
                Button("Já uso o \(AppInfo.name): restaurar backup") { restoring = true }
                    .font(.subheadline).frame(maxWidth: .infinity, minHeight: 44)
            }
        }
    }

    private var hours: some View {
        VStack(alignment: .leading, spacing: 12) {
            title("Seus horários e sua água", "Os avisos de água só tocam nesse intervalo.")
            card {
                MinutePicker(title: "Acordo às", minute: $settings.wakeMinute)
                Divider()
                MinutePicker(title: "Durmo às", minute: $settings.sleepMinute)
                Divider()
                AmountPicker.goal($settings.waterGoalMl)
                Divider()
                AmountPicker.cup($settings.cupMl)
            }
        }
        .onChange(of: settings) { _, s in refreshGuesses(s) }
    }

    private func topic(_ name: String) -> some View {
        let slots = blocks(name)
        return VStack(alignment: .leading, spacing: 12) {
            title(slots.wrappedValue.first.map(Starter.question) ?? name, "Deixei um palpite. Mude o que for diferente.")
            ForEach(slots.wrappedValue) { b in
                let one = block(b, name)
                card {
                    WeekdayChips(selection: one.weekdays)
                    MinutePicker(title: "Início", minute: one.startMinute)
                    Divider()
                    MinutePicker(title: "Fim", minute: one.endMinute)
                    if slots.wrappedValue.count > 1 {
                        Divider()
                        Button("Tirar este horário", role: .destructive) { slots.wrappedValue.removeAll { $0.id == b.id } }.frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
            HStack {
                Button("Outro horário", systemImage: "plus") {
                    guard var extra = slots.wrappedValue.last else { return }
                    extra.id = UUID()
                    extra.startMinute = (extra.endMinute + 60) % 1440
                    slots.wrappedValue.append(extra)
                }
                Spacer()
                if let a = slots.wrappedValue.first?.category, !a.isBuiltIn {
                    Button("Ícone, cor e timer", systemImage: "paintpalette") { editing = a }
                }
            }
            .font(.subheadline).frame(minHeight: 44).padding(.horizontal, 4)
        }
    }

    private var meals: some View {
        VStack(alignment: .leading, spacing: 12) {
            title("A que horas você come?", "Pode ser junto com outra coisa, como trabalhar.")
            card {
                let list = options.filter { $0.category == .refeicao && chosen.contains($0.title) }
                ForEach(list, id: \.title) { o in
                    if o.title != list.first?.title { Divider() }
                    let times = blocks(o.title).wrappedValue
                    ForEach(times) { b in
                        MinutePicker(title: times.count == 1 ? b.title : "\(b.title), \(days(b))", minute: block(b, o.title).startMinute)
                    }
                }
            }
        }
    }

    private var summary: some View {
        VStack(alignment: .leading, spacing: 12) {
            title("Seu dia ficou assim", guessed.isEmpty ? "Falta alguma coisa? Dá para mudar tudo depois, na aba Rotina."
                : "Confira o dia ou a hora de \(guessed.prefix(3).joined(separator: ", "))\(guessed.count > 3 ? " e mais \(guessed.count - 3)" : ""): você não disse, então dei um palpite.")
            Picker("Dia da semana", selection: $weekday) { ForEach(RoutineView.order, id: \.self) { Text(RoutineView.short($0)).tag($0) } }
                .pickerStyle(.segmented)
            card {
                ForEach(DaySlot.plan(routine.filter { $0.weekdays.contains(weekday) }, wake: settings.wakeMinute, sleep: settings.sleepMinute), id: \.key) { slot in
                    if case .free = slot { SlotRow(slot: slot) } else {
                        Button { if case .block(let b, _) = slot { go(b.category == .refeicao ? .meals : .topic(b.title)) } } label: { SlotRow(slot: slot) }
                            .buttonStyle(.plain)
                    }
                }
            }
            Button("Adicionar outra atividade", systemImage: "plus") { editing = RotinaCore.Category(label: "") }.font(.subheadline).frame(maxWidth: .infinity, minHeight: 44)
        }
    }

    private var permission: some View {
        VStack(alignment: .leading, spacing: 16) {
            title("Avisos na hora certa", "O iPhone vai pedir permissão para notificações. Sem ela, os lembretes não tocam.")
            Label("Marcar, adiar ou iniciar o timer direto na notificação", systemImage: "bell.badge.fill")
            Label("Timer e próximo bloco na Ilha Dinâmica", systemImage: "timer")
            Label("Dados guardados só neste iPhone", systemImage: "lock.fill")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    // MARK: Peças

    private func days(_ b: RoutineBlock) -> String { RoutineView.order.filter { b.weekdays.contains($0) }.map { RoutineView.short($0) }.joined(separator: " ") }

    private func round(_ icon: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: icon).font(.headline).frame(width: 32, height: 32) }
            .secondaryAction().buttonBorderShape(.circle).accessibilityLabel(label)
    }

    private func title(_ a: String, _ b: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(a).font(.largeTitle.bold())
            Text(b).foregroundStyle(.secondary)
        }
        .padding(.bottom, 8)
    }

    private func card<C: View>(@ViewBuilder _ content: () -> C) -> some View {
        VStack(spacing: 14, content: content)
            .padding(16)
            .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 22))
    }

    // MARK: Respostas

    private var routine: [RoutineBlock] { options.filter { chosen.contains($0.title) }.flatMap { blocks($0.title).wrappedValue } }

    private var canContinue: Bool {
        guard case .topic(let name) = step else { return !chosen.isEmpty }
        return blocks(name).wrappedValue.allSatisfy { !$0.weekdays.isEmpty }
    }

    private func blocks(_ name: String) -> Binding<[RoutineBlock]> {
        Binding(get: { answers[name] ?? options.filter { $0.title == name } }, set: { answers[name] = $0 })
    }

    /// Um horário, achado pelo id: tirar um da lista não pode derrubar os que ainda estão na tela.
    private func block(_ b: RoutineBlock, _ name: String) -> Binding<RoutineBlock> {
        let list = blocks(name)
        return Binding(get: { list.wrappedValue.first { $0.id == b.id } ?? b },
                       set: { new in if let i = list.wrappedValue.firstIndex(where: { $0.id == b.id }) { list.wrappedValue[i] = new } })
    }

    private func addOwn(_ a: RotinaCore.Category) {
        let known = options.first { $0.title.caseInsensitiveCompare(a.label) == .orderedSame }
        if known == nil { options.append(Starter.custom(a)) }
        let title = known?.title ?? a.label
        chosen.insert(title)
        // Lembrou no fim da conversa: pergunta já.
        if step == .review { go(known?.category == .refeicao ? .meals : .topic(title)) }
    }

    /// Nome, ícone ou cor novos valem em tudo que usa a atividade. O nome só muda onde era o dela.
    private func restyle(_ old: RotinaCore.Category, _ new: RotinaCore.Category) {
        let taken = options.contains { $0.title == new.label && $0.category.id != old.id }
        func fix(_ b: RoutineBlock) -> RoutineBlock {
            guard b.category.id == old.id else { return b }
            var b = b
            b.category = new
            if b.title == old.label, !taken { b.title = new.label }
            return b
        }
        let titles = Dictionary(uniqueKeysWithValues: options.map { ($0.title, fix($0).title) })
        answers = Dictionary(answers.map { (titles[$0.key] ?? $0.key, $0.value.map(fix)) }, uniquingKeysWith: { a, _ in a })
        chosen = Set(chosen.map { titles[$0] ?? $0 })
        options = options.map(fix)
        if case .topic(let name) = step { step = .topic(titles[name] ?? name) }
    }

    private func go(_ to: Step) { listener.stop(); withAnimation { step = to } }

    private func close() {
        listener.stop()
        router.telling = false
        router.reviewing = false
    }

    /// Leva o que foi dito para as respostas. A conferência mostra o resultado, e nada foi salvo ainda.
    private func told() {
        let s = spoken
        settings.wakeMinute = s.wake ?? settings.wakeMinute
        settings.sleepMinute = s.sleep ?? settings.sleepMinute
        settings.waterGoalMl = s.waterMl ?? settings.waterGoalMl
        settings.cupMl = s.cupMl ?? settings.cupMl
        refreshGuesses(settings)
        let before = options.map { Starter.Topic(title: $0.title, blocks: blocks($0.title).wrappedValue, chosen: chosen.contains($0.title)) }
        let after = Starter.hearing(s, before, review: review)
        for t in after where !before.contains(t) || !options.contains(where: { $0.title == t.title }) {
            if !options.contains(where: { $0.title == t.title }) { options.append(t.blocks[0]) }
            if t.chosen { answers[t.title] = t.blocks }
        }
        chosen = Set(after.filter(\.chosen).map(\.title))
        guessed = s.guessed
        go(.review)
    }

    private func refreshGuesses(_ s: Settings) {
        for fresh in Starter.suggestions(wake: max(DayClock.cutoffMinute, s.wakeMinute), sleep: s.sleepMinute) {
            if let i = options.firstIndex(where: { $0.title == fresh.title }) { options[i].startMinute = fresh.startMinute }
        }
    }

    private func next() {
        guard isLast else { go(steps[index + 1]); return }
        var s = settings
        s.wakeMinute = max(DayClock.cutoffMinute, s.wakeMinute)
        let list = routine
        Task {
            if !review { _ = await Notifier.shared.requestPermission() }
            store.apply { d, now, _ in
                var edited = opened
                Starter.apply(list, s, to: &edited, now)
                d.replay(opened, edited)
            }
            router.story = ""
            close()
        }
    }
}

/// Conteúdo curto encosta embaixo, perto do polegar; se não couber, começa pelo título.
private struct BottomAligned: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 18, *) { content.defaultScrollAnchor(.bottom, for: .alignment) } else { content }
    }
}
