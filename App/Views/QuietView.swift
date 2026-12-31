import RotinaCore
import SwiftUI

/// Em quais atividades o Foco do iPhone liga junto com o timer.
struct QuietView: View {
    @Environment(Store.self) private var store

    var body: some View {
        List {
            Section {
                ForEach(store.data.allActivities.filter(\.hasTimer)) { a in
                    NavigationLink { QuietGuide(activity: a) } label: {
                        HStack(spacing: 12) {
                            CategoryIcon(category: a)
                            Text(a.label)
                            Spacer()
                            Text(store.data.quiet[a.id] == nil ? "Configurar" : "Ligado").foregroundStyle(.secondary)
                        }
                    }
                }
            } footer: {
                Text("Ao iniciar o timer pelo app, pela Ilha ou por um aviso, o Foco escolhido liga junto e se desliga na hora de terminar. Pela Siri, ele não liga.")
            }
        }
        .navigationTitle("Foco por atividade")
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// O passo a passo de uma atividade. Só vale depois de o teste funcionar.
struct QuietGuide: View {
    @Environment(Store.self) private var store
    @Environment(\.openURL) private var openURL
    var activity: RotinaCore.Category

    private var name: String { FocusMode.shortcut(activity.label) }
    private var isOn: Bool { store.data.quiet[activity.id] != nil }

    var body: some View {
        List {
            if isOn {
                Section {
                    Toggle("Ligar o Foco com o timer", isOn: Binding(get: { isOn }, set: { _ in store.apply { d, _, _ in d.quiet[activity.id] = nil } }))
                } footer: { Text("Quem pode avisar você fica em Ajustes › Foco. Para ligar de novo depois, é só repetir o teste.") }
            }
            Section("1. Escolha quem passa") {
                Text("No app Ajustes, abra **Foco**, escolha um, como Trabalho, ou crie outro. Marque as pessoas e os apps que ainda podem avisar, e inclua o \(AppInfo.name).")
            }
            Section {
                Button { UIPasteboard.general.string = name; openURL(URL(string: "shortcuts://create-shortcut")!) } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "plus.square.on.square").foregroundStyle(.tint)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Criar atalho")
                            Text("Copia o nome e abre o app Atalhos").font(.subheadline).foregroundStyle(Color.secondary)
                        }
                    }
                }
                step(1, "No alto, toque em **Novo Atalho**, depois em Renomear, e cole **\(name)**.")
                step(2, "Busque a ação **Fim do foco**, do \(AppInfo.name), e toque nela.")
                step(3, "Busque **Definir Foco** e toque nela. Na frase que aparece, deixe **Ativar** e escolha o seu Foco.")
                step(4, "Depois de **até**, toque em **Desativado** e escolha **Horário** (ou **Hora**).")
                step(5, "Toque na hora que apareceu, depois em **Selecionar Variável**, e escolha **Fim do foco**.")
            } header: { Text("2. Crie o atalho") } footer: {
                if store.data.quiet.keys.contains(where: { $0 != activity.id }) {
                    Text("Mais rápido: no app Atalhos, segure no que você já fez, toque em Duplicar e troque só o nome e o Foco.")
                }
            }
            Section {
                Button("Testar", systemImage: "play.fill") { FocusMode.shared.test(activity) }
            } header: { Text("3. Teste") } footer: { Text("O app Atalhos abre por um instante e volta. Se o iPhone pedir permissão, permita sempre.") }
        }
        .navigationTitle("Foco em \(activity.label)")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func step(_ n: Int, _ text: LocalizedStringKey) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 12) {
            Text("\(n)").font(.body.bold()).monospacedDigit().foregroundStyle(.secondary)
            Text(text)
        }
        .accessibilityElement(children: .combine)
    }
}

/// No timer: diz se o Foco está ligado e, se não, liga com um toque.
struct QuietChip: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router
    var session: ActiveSession
    private let focus = FocusMode.shared

    var body: some View {
        if store.data.quiet[session.category.id] == nil {
            chip("Silenciar em \(session.category.label)", "moon") { router.sheet = .quiet(session.category) }
        } else if focus.covers(session) {
            Label("Foco ligado", systemImage: "moon.fill").font(.subheadline.weight(.medium)).foregroundStyle(.tint).frame(minHeight: 44)
        } else if !session.isPaused {
            chip("Ligar o Foco", "moon") { focus.follow() }
        }
    }

    private func chip(_ text: String, _ icon: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Label(text, systemImage: icon).font(.subheadline.weight(.medium)).frame(minHeight: 44).contentShape(.rect) }
            .buttonStyle(.plain).foregroundStyle(.secondary)
    }
}
