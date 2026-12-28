import XCTest

final class FlowTests: XCTestCase {
    let app = XCUIApplication()
    let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    override func setUp() { continueAfterFailure = true }

    private func shot(_ name: String) {
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = name
        a.lifetime = .keepAlways
        add(a)
    }

    private func allowNotifications() {
        for label in ["Permitir", "Allow"] {
            let b = springboard.buttons[label]
            if b.waitForExistence(timeout: 4) { b.tap(); return }
        }
    }

    func testOnboardingCreatesRoutine() {
        app.launchArguments = ["-uiReset"]
        app.launch()
        shot("01-inicio")
        app.buttons["Continuar"].tap()
        shot("02-horarios")
        app.buttons["Continuar"].tap()
        app.buttons["Começar"].tap()
        allowNotifications()
        XCTAssertTrue(app.staticTexts["Almoço"].waitForExistence(timeout: 10))
        shot("03-primeiro-dia")
    }

    func testDailyFlow() {
        app.launchArguments = ["-uiReset", "-uiDemo"]
        app.launch()
        XCTAssertTrue(app.staticTexts["750 ml de 2,0 L"].waitForExistence(timeout: 10))
        app.buttons["Registrar 250 mililitros de água"].tap()
        XCTAssertTrue(app.staticTexts["1,0 L de 2,0 L"].waitForExistence(timeout: 5))
        shot("10-hoje")

        app.tabBars.buttons["Tarefas"].tap()
        let field = app.textFields["Nova tarefa"]
        field.tap()
        field.typeText("Ligar para o cliente\n")
        XCTAssertTrue(app.staticTexts["Ligar para o cliente"].waitForExistence(timeout: 5))
        shot("11-tarefas")
        app.swipeDown()

        app.tabBars.buttons["Rotina"].tap()
        XCTAssertTrue(app.buttons["Novo bloco"].waitForExistence(timeout: 5))
        shot("12-rotina")
        app.tabBars.buttons["Mais"].tap()
        shot("13-mais")
        app.tabBars.buttons["Foco"].tap()
        shot("14-foco")

        app.tabBars.buttons["Hoje"].tap()
        app.buttons["Iniciar Estudo"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Concluir"].waitForExistence(timeout: 5))
        shot("15-sessao")

        // Ilha Dinâmica fora do app.
        XCUIDevice.shared.press(.home)
        sleep(3)
        shot("20-ilha-compacta")
        springboard.coordinate(withNormalizedOffset: .init(dx: 0.5, dy: 0.03)).press(forDuration: 1.2)
        sleep(2)
        shot("21-ilha-expandida")
        let pause = springboard.buttons["Pausar"]
        XCTAssertTrue(pause.waitForExistence(timeout: 5), "a Ilha deveria mostrar os controles da sessão")
        pause.tap()
        sleep(2)
        shot("22-ilha-apos-pausar")
        let resume = springboard.buttons["Continuar"]
        if !resume.waitForExistence(timeout: 8) {
            // A Ilha pode ter recolhido depois do toque: expande de novo antes de conferir.
            springboard.coordinate(withNormalizedOffset: .init(dx: 0.5, dy: 0.03)).press(forDuration: 1.2)
            _ = resume.waitForExistence(timeout: 8)
        }
        shot("23-ilha-conferida")
        let islandUpdated = resume.exists

        app.activate()
        let appPaused = app.staticTexts["pausado"].waitForExistence(timeout: 10)
        shot("24-app-apos-ilha")
        XCTAssertTrue(appPaused, "o app deveria refletir a pausa feita na Ilha")
        XCTAssertTrue(islandUpdated, "a Ilha deveria mostrar Continuar depois da pausa")
        app.buttons["Concluir"].tap()
        app.tabBars.buttons["Hoje"].tap()
        XCTAssertTrue(app.buttons["Desmarcar Estudo"].waitForExistence(timeout: 5))
        shot("25-estudo-feito")
    }
}
