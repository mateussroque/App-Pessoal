import RotinaCore
import SwiftUI

/// Uma pasta da própria pessoa faz a ponte: cada aparelho escreve o seu arquivo e lê os dos outros.
struct SyncView: View {
    @Environment(Store.self) private var store
    private var sync: FolderSync { .shared }
    @State private var picking = false
    @State private var found: FolderSync.Found?

    var body: some View {
        List {
            if sync.isOn {
                Section {
                    Label {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(sync.problem != nil ? "Sem sincronizar agora" : sync.last.map { "Em dia às \($0.formatted(.dateTime.hour().minute().locale(ptBR)))" } ?? "Sincronizando")
                            Text(sync.others.isEmpty ? "Nenhum outro aparelho por enquanto" : "Com \(sync.others.joined(separator: ", "))")
                                .font(.subheadline).foregroundStyle(.secondary)
                        }
                    } icon: { Image(systemName: sync.problem == nil ? "arrow.triangle.2.circlepath" : "exclamationmark.icloud") }
                    Button("Parar de sincronizar", role: .destructive) { Task { await sync.stop() } }
                } footer: { Text("As mudanças levam o tempo da sua nuvem, em geral menos de um minuto com o app aberto. O timer em andamento e os avisos continuam sendo de cada aparelho.") }
            } else {
                Section {
                    Button { picking = true } label: { Label("Escolher a pasta", systemImage: "folder") }
                    #if DEBUG
                    if let demo = DemoData.cloud { Button("Pasta de teste") { chosen(demo) } }
                    #endif
                } footer: { Text("Escolha a mesma pasta em todos os aparelhos, no iCloud Drive ou em outra nuvem sua. O \(AppInfo.name) cria nela uma pasta “\(AppInfo.name)”. Não há servidor nem conta do \(AppInfo.name): os arquivos ficam na sua nuvem.") }
            }
            if let problem = sync.problem { Section { Text(problem).foregroundStyle(.red) } }
        }
        .navigationTitle("Sincronizar aparelhos")
        .navigationBarTitleDisplayMode(.inline)
        .fileImporter(isPresented: $picking, allowedContentTypes: [.folder]) { if case .success(let url) = $0 { chosen(url) } }
        .confirmationDialog("Já existe uma rotina nessa pasta", isPresented: Binding(get: { found != nil }, set: { if !$0 { found = nil } }),
                            titleVisibility: .visible, presenting: found) { f in
            Button("Usar a da pasta") { Task { await sync.start(f, keep: false) } }
            Button("Juntar as duas") { Task { await sync.start(f, keep: true) } }
            Button("Cancelar", role: .cancel) {}
        } message: { f in Text("Ela veio de \(f.names). O que fazer com a deste iPhone?") }
    }

    private func chosen(_ url: URL) {
        Task {
            guard let f = await sync.look(url) else { return }
            // Só pergunta quando há duas rotinas para escolher.
            if store.data.onboarded, f.hasRoutine { found = f } else { await sync.start(f, keep: false) }
        }
    }
}
