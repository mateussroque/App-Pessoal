import XCTest

final class FlowTests: XCTestCase {
    let prumo = XCUIApplication()
    let app = XCUIApplication(bundleIdentifier: "com.apple.shortcuts")
    var n = 10
    func shot(_ name: String) {
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = "\(n)-\(name)"; a.lifetime = .keepAlways; add(a); n += 1
        print("SONDA> foto \(name)")
    }
    func at(_ x: Double, _ y: Double) { app.coordinate(withNormalizedOffset: .init(dx: x, dy: y)).tap(); sleep(3) }
    func find(_ words: [String]) -> XCUIElement? {
        for w in words {
            let e = app.descendants(matching: .any).matching(NSPredicate(format: "label ==[c] %@", w)).firstMatch
            if e.waitForExistence(timeout: 3) { print("SONDA> achei \(w) \(e.elementType.rawValue) \(e.frame)"); return e }
        }
        print("SONDA> nao achei \(words)"); return nil
    }
    func search(_ text: String) {
        let field = app.searchFields.firstMatch
        if field.waitForExistence(timeout: 10) { field.tap() } else { at(0.4, 0.539) }
        sleep(2)
        app.typeText(text); sleep(4)
    }
    func testMonta() {
        continueAfterFailure = true
        prumo.launchArguments = ["-uiReset", "-uiDemo", "-uiFoco"]
        prumo.launch(); sleep(6); shot("prumo")
        app.launch(); sleep(4)
        for label in ["Continuar", "Agora Não", "OK"] where app.buttons[label].exists { app.buttons[label].tap(); sleep(2) }
        XCUIDevice.shared.system.open(URL(string: "shortcuts://create-shortcut")!)
        sleep(6); shot("novo")
        search("Fim do foco"); shot("busca-fim")
        if let e = find(["Fim do foco"]) { e.tap() } else { at(0.4, 0.2) }
        sleep(4); shot("fim")
        search("Definir Foco"); shot("busca-foco")
        // Teclado fora do caminho antes de tocar no resultado.
        if app.keyboards.buttons["Search"].exists { app.keyboards.buttons["Search"].tap() } else if app.keyboards.buttons["Buscar"].exists { app.keyboards.buttons["Buscar"].tap() }
        sleep(3); shot("sem-teclado")
        at(0.5, 0.257)
        sleep(6); shot("foco")
        if app.searchFields.firstMatch.exists, !app.staticTexts["Fim do foco"].exists { at(0.3, 0.257); sleep(8); shot("foco-2") }
        sleep(15); shot("foco-depois")
        for t in app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS[c] 'perturb' OR label CONTAINS[c] 'até' OR label CONTAINS[c] 'ativ' OR label CONTAINS[c] 'lig'")).allElementsBoundByIndex.prefix(12) { print("SONDA> peça \(t.elementType.rawValue) [\(t.label)] \(t.frame)") }
        if let e = find(["Desativar", "Desligar", "Desativado"]) { e.tap(); sleep(3); shot("ligar") }
        if let e = find(["Ativar", "Ligar", "Ativado"]) { e.tap(); sleep(3); shot("ligado") }
        if let e = find(["Desativado", "Desligado", "Desativar", "Ser Desativado"]) { e.tap(); sleep(3); shot("ate") }
        if let e = find(["Hora", "Horário"]) { e.tap(); sleep(3); shot("hora") }
        let v = app.descendants(matching: .any).matching(NSPredicate(format: "label MATCHES %@", ".*[0-9]{1,2}:[0-9]{2}.*")).allElementsBoundByIndex
        for e in v.prefix(6) { print("SONDA> hora? \(e.label) \(e.frame)") }
        if let e = v.last, e.isHittable { e.press(forDuration: 1.2); sleep(3); shot("variavel") }
    }
}
