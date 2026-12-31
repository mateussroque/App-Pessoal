import XCTest

final class FlowTests: XCTestCase {
    let app = XCUIApplication(bundleIdentifier: "com.apple.shortcuts")
    var n = 10
    func shot(_ name: String) {
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = "\(n)-\(name)"; a.lifetime = .keepAlways; add(a); n += 1
        let labels = app.debugDescription.split(separator: "\n").filter { $0.contains("label:") || $0.contains("identifier:") || $0.contains("placeholder") }
            .map { $0.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: #"0x[0-9a-f]+, "#, with: "", options: .regularExpression) }
        for l in labels.prefix(140) { print("SONDA> [\(name)] \(l.prefix(200))") }
    }
    func testSonda() {
        continueAfterFailure = true
        app.launch(); sleep(6); shot("abre")
        for label in ["Continuar", "Continue", "Agora Não", "OK"] where app.buttons[label].exists { app.buttons[label].tap(); sleep(3) }
        shot("inicio")
        XCUIDevice.shared.system.open(URL(string: "shortcuts://create-shortcut")!)
        sleep(6); shot("novo")
        let search = app.searchFields.firstMatch
        if search.exists { search.tap(); sleep(2); search.typeText("Foco"); sleep(4) }
        shot("busca")
        let set = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS[c] 'Definir Foco' OR label CONTAINS[c] 'Set Focus' OR label CONTAINS[c] 'Definir modo Foco'")).firstMatch
        if set.exists { set.tap(); sleep(4) }
        shot("acao")
        // Um atalho que não existe: o que a pessoa vê?
        XCUIDevice.shared.system.open(URL(string: "shortcuts://x-callback-url/run-shortcut?name=Prumo%20Nada&x-error=rotinapessoal%3A%2F%2Fhoje&x-success=rotinapessoal%3A%2F%2Ffoco")!)
        sleep(6); shot("nao-existe")
    }
}
