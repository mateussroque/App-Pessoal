import RotinaCore
import SwiftUI

/// A pessoa conta o dia e vê, na hora, o que deu para entender.
struct TellView: View {
    @Binding var text: String
    var spoken: Spoken
    var listener: Listener

    private static let example = "Acordo às 7, trabalho das 9 às 18 de segunda a sexta, almoço ao meio-dia, treino segunda, quarta e sexta às 19h e durmo às 23h."

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Conte o seu dia").font(.largeTitle.bold())
                Text("Do seu jeito, falando ou escrevendo. Nada é salvo antes de você conferir.").foregroundStyle(.secondary)
            }
            .padding(.bottom, 8)
            TextField(Self.example, text: $text, axis: .vertical)
                .lineLimit(5...10)
                .disabled(listener.isListening)
                .padding(16)
                .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 22))
                .overlay { RoundedRectangle(cornerRadius: 22).strokeBorder(.tint, lineWidth: listener.isListening ? 2 : 0) }
                .accessibilityLabel("O seu dia")
            if let problem = listener.problem {
                Label(problem, systemImage: "mic.slash").font(.subheadline).foregroundStyle(.secondary).padding(.horizontal, 4)
            } else if listener.isListening {
                Label("Ouvindo. Toque em Parar quando terminar.", systemImage: "waveform").symbolEffect(.variableColor.iterative)
                    .font(.subheadline).foregroundStyle(.tint).padding(.horizontal, 4)
            }
            if !spoken.isEmpty { understood }
            if !spoken.missed.isEmpty {
                Text("Não encaixei: \(spoken.missed.map { "\u{201C}\($0)\u{201D}" }.joined(separator: ", ")). Diga também a hora, como \u{201C}violão às 20h\u{201D}.")
                    .font(.footnote).foregroundStyle(.secondary).padding(.horizontal, 4)
            }
        }
    }

    private var understood: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("O que entendi").font(.headline).accessibilityAddTraits(.isHeader)
            let day = [spoken.wake.map { "Acordo às \(hhmm($0))" }, spoken.sleep.map { "Durmo às \(hhmm($0))" },
                       spoken.waterMl.map { "Água: \(litros($0))" }, spoken.cupMl.map { "Copo de \(litros($0))" }].compactMap { $0 }
            if !day.isEmpty { Text(day.joined(separator: " · ")) }
            ForEach(Array(spoken.blocks.enumerated()), id: \.offset) { _, b in
                HStack(spacing: 12) {
                    CategoryIcon(category: b.category)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(b.title).fontWeight(.semibold)
                        Text(weekdaysText(b.weekdays) + (spoken.guessed.contains(b.title) ? " · palpite" : "")).font(.subheadline).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(hhmm(b.startMinute)).fontWeight(.semibold)
                        Text("até \(hhmm(b.endMinute))").font(.subheadline).foregroundStyle(.secondary)
                    }
                    .monospacedDigit()
                }
                .accessibilityElement(children: .combine)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 22))
        .animation(.snappy, value: spoken.blocks.count)
    }
}

/// Uma ação principal por vez: falar, parar, conferir.
struct TellActions: View {
    @Binding var text: String
    var spoken: Spoken
    var listener: Listener
    var done: () -> Void

    var body: some View {
        if listener.isListening {
            Button { listener.stop() } label: { WideLabel(text: "Parar", icon: "stop.fill") }.primaryAction()
        } else if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            Button(action: talk) { WideLabel(text: "Falar", icon: "mic.fill") }.primaryAction()
        } else {
            Button(action: talk) { Image(systemName: "mic.fill").font(.headline).frame(width: 32, height: 32) }
                .secondaryAction().buttonBorderShape(.circle).accessibilityLabel("Continuar falando")
            Button(action: done) { WideLabel(text: "Conferir") }.primaryAction().disabled(spoken.isEmpty)
        }
    }

    private func talk() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        Task { await listener.start(after: text) { text = $0 } }
    }
}
