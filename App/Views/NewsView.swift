import RotinaCore
import SwiftUI

/// O que mudou desde a última vez. Aparece uma vez depois de atualizar; em Resumo, sempre que a pessoa quiser.
enum News {
    /// Aumente ao trocar a lista: é o que faz a folha aparecer de novo.
    private static let edition = 1
    private static let key = "novidades"

    struct Item: Identifiable {
        var icon: String
        var color: Color
        var title: String
        var text: String
        var id: String { title }
    }

    static let items = [
        Item(icon: "checklist", color: .prumo, title: "Tarefas com itens", text: "Escreva \u{201C}Mercado: leite, pão e ovos\u{201D} e marque um por um. Cada tarefa também tem anotações e o próprio timer."),
        Item(icon: "cup.and.saucer", color: .brown, title: "Foco em rodadas", text: "Quando o tempo acabar, toque em Pausa: 5 min de descanso e mais uma rodada igual."),
        Item(icon: "party.popper", color: .orange, title: "Feriados", text: "O aviso chega na véspera. Em Hoje, um toque tira o trabalho do dia."),
        Item(icon: "moon.zzz", color: .indigo, title: "Férias com data marcada", text: "Em Hoje, Tirar folga › Escolher as datas. Os avisos param e a sequência continua."),
        Item(icon: "target", color: .green, title: "Objetivo da semana", text: "Em Resumo, toque em uma atividade e escolha quantas horas quer fazer."),
        Item(icon: "square.and.pencil", color: .pink, title: "Nota do dia", text: "À noite, em Hoje, conte como foi. As notas ficam em Resumo, nas últimas 4 semanas."),
        Item(icon: "switch.2", color: .agua, title: "Central de Controle", text: "Água e timer sem abrir o app, no iOS 18 ou mais novo. Adicione pelo + da Central."),
        Item(icon: "waveform", color: .purple, title: "Mais com a Siri", text: "Diga \u{201C}Terminei no \(AppInfo.name)\u{201D} ou \u{201C}Anotar meu dia no \(AppInfo.name)\u{201D}."),
    ]

    /// Quem está chegando agora não precisa saber o que mudou.
    @MainActor static func showOnce(_ store: Store, _ router: Router) {
        let seen = UserDefaults.standard.integer(forKey: key)
        guard seen < edition else { return }
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains(where: { $0.hasPrefix("-ui") }) { return }
        #endif
        if store.data.onboarded {
            guard router.sheet == nil else { return } // veio de um aviso: fica para a próxima
            router.sheet = .news
        }
        UserDefaults.standard.set(edition, forKey: key)
    }
}

struct NewsView: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 28) {
                Text("Novidades").font(.system(.largeTitle, design: .rounded, weight: .bold)).accessibilityAddTraits(.isHeader)
                ForEach(News.items) { item in
                    HStack(alignment: .top, spacing: 16) {
                        Image(systemName: item.icon).font(.title2).foregroundStyle(item.color).frame(width: 36)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(item.title).font(.headline)
                            Text(item.text).font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                    .accessibilityElement(children: .combine)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 28).padding(.top, 44).padding(.bottom, 24)
        }
        .bottomActions { Button { dismiss() } label: { WideLabel(text: "Continuar") }.primaryAction() }
        .solidSheet()
        .presentationDragIndicator(.visible)
    }
}
