import RotinaCore
import SwiftUI

struct OnboardingView: View {
    @Environment(Store.self) private var store
    @State private var step = 0
    @State private var settings = Settings()
    @State private var restoring = false
    @State private var categories = Set(RotinaCore.Category.allCases)

    var body: some View {
        VStack(spacing: 0) {
            PlumbView(pending: 2 - step).scaleEffect(1.1).frame(width: 84, height: 97).padding(.top, 24)
            ScrollView {
                switch step {
                case 0: categoriesStep
                case 1: hoursStep
                default: permissionStep
                }
            }
            .modifier(BottomAligned())
            .scrollBounceBehavior(.basedOnSize)
            HStack(spacing: 12) {
                if step > 0 {
                    Button { withAnimation { step -= 1 } } label: { Image(systemName: "chevron.left").font(.headline).frame(width: 32, height: 32) }
                        .secondaryAction().buttonBorderShape(.circle).accessibilityLabel("Voltar")
                }
                Button(action: next) { WideLabel(text: step < 2 ? "Continuar" : "Começar") }.primaryAction()
            }
            .padding(.horizontal, 20).padding(.vertical, 12)
        }
        .modifier(BackupImporter(isPresented: $restoring))
    }

    private var categoriesStep: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let problem = store.problem {
                Label(problem, systemImage: "exclamationmark.triangle.fill").font(.subheadline).foregroundStyle(.red)
            }
            title("O que entra na sua rotina?", "Vou montar uma base com horários. Você ajusta tudo depois.")
            ForEach(RotinaCore.Category.allCases, id: \.self) { c in
                let on = categories.contains(c)
                Button { if categories.remove(c) == nil { categories.insert(c) } } label: {
                    HStack(spacing: 12) {
                        CategoryIcon(category: c)
                        Text(c == .refeicao ? "Refeições" : c.label).font(.headline).foregroundStyle(Color.primary)
                        Spacer()
                        Image(systemName: on ? "checkmark.circle.fill" : "circle").font(.title2).foregroundStyle(on ? AnyShapeStyle(.tint) : AnyShapeStyle(.tertiary))
                    }
                    .padding(12)
                    .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 22))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
            Button("Já uso o \(AppInfo.name): restaurar backup") { restoring = true }
                .font(.subheadline).frame(maxWidth: .infinity, minHeight: 44)
        }
        .padding(.horizontal, 16).padding(.bottom, 12)
    }

    private var hoursStep: some View {
        VStack(alignment: .leading, spacing: 12) {
            title("Seus horários e sua água", "Os avisos de água só tocam nesse intervalo.")
            VStack(spacing: 14) {
                MinutePicker(title: "Acordo às", minute: $settings.wakeMinute)
                Divider()
                MinutePicker(title: "Durmo às", minute: $settings.sleepMinute)
                Divider()
                Stepper("Meta de água: \(litros(settings.waterGoalMl))", value: $settings.waterGoalMl, in: 500...6000, step: 100)
                Divider()
                Stepper("Meu copo: \(settings.cupMl) ml", value: $settings.cupMl, in: 100...1000, step: 50)
            }
            .padding(16)
            .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 22))
        }
        .padding(.horizontal, 16).padding(.bottom, 12)
    }

    private var permissionStep: some View {
        VStack(alignment: .leading, spacing: 16) {
            title("Avisos na hora certa", "O iPhone vai pedir permissão para notificações. Sem ela, os lembretes não tocam.")
            Label("Marcar, adiar ou iniciar o timer direto na notificação", systemImage: "bell.badge.fill")
            Label("Timer e próximo bloco na Ilha Dinâmica", systemImage: "timer")
            Label("Dados guardados só neste iPhone", systemImage: "lock.fill")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 16).padding(.bottom, 24)
    }

    private func title(_ a: String, _ b: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(a).font(.largeTitle.bold())
            Text(b).foregroundStyle(.secondary)
        }
        .padding(.bottom, 8)
    }

    private func next() {
        guard step == 2 else { withAnimation { step += 1 }; return }
        var s = settings
        s.wakeMinute = max(DayClock.cutoffMinute, s.wakeMinute)
        Task {
            _ = await Notifier.shared.requestPermission()
            store.apply { d, now, _ in
                d.settings = s
                d.blocks = Starter.blocks(wake: s.wakeMinute, sleep: s.sleepMinute, categories: categories, createdAt: now)
                d.onboarded = true
            }
        }
    }
}

/// Conteúdo curto encosta embaixo, perto do polegar; se não couber, começa pelo título.
private struct BottomAligned: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 18, *) { content.defaultScrollAnchor(.bottom, for: .alignment) } else { content }
    }
}
