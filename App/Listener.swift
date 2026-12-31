import AVFoundation
import RotinaCore
import Speech
import SwiftUI

/// O ditado do iPhone, só com o que roda dentro do aparelho: a voz não sai daqui.
@MainActor @Observable
final class Listener {
    private(set) var isListening = false
    /// O que impediu de ouvir, já em palavras para a pessoa.
    private(set) var problem: String?

    private var engine: AVAudioEngine?
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var said = Dictation()
    /// Cada vez que a pessoa toca em Falar. O resto de uma fala anterior não entra na nova.
    private var turn = 0

    private struct NoMicrophone: Error {}

    /// Ouve até `stop`. `heard` recebe o texto inteiro, com `text` na frente, a cada palavra nova.
    func start(after text: String, _ heard: @escaping (String) -> Void) async {
        guard !isListening else { return }
        problem = nil
        guard await Self.askSpeech(), await AVAudioApplication.requestRecordPermission() else {
            problem = "Sem permissão não dá para ouvir. Libere Microfone e Reconhecimento de Fala em Ajustes, na página do \(AppInfo.name), ou escreva."
            return
        }
        guard let recognizer = SFSpeechRecognizer(locale: Locale(identifier: "pt-BR")), recognizer.supportsOnDeviceRecognition, recognizer.isAvailable else {
            problem = "Este iPhone ainda não entende português sem internet. Toque no texto e use o microfone do teclado."
            return
        }
        let request = SFSpeechAudioBufferRecognitionRequest()
        request.requiresOnDeviceRecognition = true
        request.shouldReportPartialResults = true
        request.taskHint = .dictation
        request.contextualStrings = Starter.suggestions(wake: 0, sleep: 0).map(\.title)
        let engine = AVAudioEngine()
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)
            guard engine.inputNode.outputFormat(forBus: 0).sampleRate > 0 else { throw NoMicrophone() }
            Self.feed(request, from: engine)
            engine.prepare()
            try engine.start()
        } catch {
            engine.inputNode.removeTap(onBus: 0)
            problem = "O microfone está ocupado. Tente de novo em instantes ou escreva."
            return
        }
        turn += 1
        let mine = turn
        said = Dictation(text)
        self.engine = engine
        self.request = request
        isListening = true
        task = Self.recognize(request, with: recognizer) { [weak self] words, ended in
            Task { @MainActor in
                guard let self, self.turn == mine else { return }
                if let words, !words.isEmpty { heard(self.said.hear(words)) }
                if ended { self.stop() }
            }
        }
    }

    /// Para de ouvir. As últimas palavras ainda podem chegar logo em seguida.
    func stop() {
        guard isListening else { return }
        isListening = false
        engine?.inputNode.removeTap(onBus: 0)
        engine?.stop()
        engine = nil
        request?.endAudio()
        request = nil
        task?.finish()
        task = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    // O som e as respostas chegam fora da tela: estas funções não podem ficar presas a ela.

    private nonisolated static func askSpeech() async -> Bool {
        await withCheckedContinuation { c in SFSpeechRecognizer.requestAuthorization { c.resume(returning: $0 == .authorized) } }
    }

    private nonisolated static func feed(_ request: SFSpeechAudioBufferRecognitionRequest, from engine: AVAudioEngine) {
        engine.inputNode.installTap(onBus: 0, bufferSize: 1024, format: engine.inputNode.outputFormat(forBus: 0)) { buffer, _ in request.append(buffer) }
    }

    private nonisolated static func recognize(_ request: SFSpeechRecognitionRequest, with r: SFSpeechRecognizer,
                                              _ heard: @escaping @Sendable (String?, Bool) -> Void) -> SFSpeechRecognitionTask {
        r.recognitionTask(with: request) { result, error in heard(result?.bestTranscription.formattedString, error != nil || result?.isFinal == true) }
    }
}
