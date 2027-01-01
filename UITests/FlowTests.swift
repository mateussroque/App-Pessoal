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
        let title = app.staticTexts["O que entra na sua rotina?"]
        XCTAssertTrue(title.exists && title.frame.minY >= app.scrollViews.firstMatch.frame.minY - 1, "o título precisa caber na primeira tela")
        assertBrandColor(app.buttons["Continuar"])
        // Algo que só a pessoa faz.
        let other = app.buttons["Outra atividade"]
        for _ in 0..<4 where !other.isHittable { app.swipeUp() }
        sleep(1)
        other.tap()
        let name = app.textFields["Nome da atividade"]
        XCTAssertTrue(name.waitForExistence(timeout: 5))
        name.tap()
        name.typeText("Piano")
        shot("01b-atividade")
        app.buttons["Salvar"].tap()
        XCTAssertTrue(app.buttons["Continuar"].waitForExistence(timeout: 5))
        sleep(1)
        app.buttons["Continuar"].tap()
        shot("02-horarios")
        app.buttons["Continuar"].tap()
        XCTAssertTrue(app.staticTexts["Quando você trabalha?"].waitForExistence(timeout: 5))
        sleep(1)
        shot("02b-trabalho")
        app.buttons["Usar os palpites e revisar"].tap()
        XCTAssertTrue(app.staticTexts["Seu dia ficou assim"].waitForExistence(timeout: 5))
        sleep(1)
        shot("02c-seu-dia")
        app.buttons["Continuar"].tap()
        sleep(1)
        shot("03-avisos")
        app.buttons["Começar"].tap()
        allowNotifications()
        XCTAssertTrue(app.navigationBars["Hoje"].waitForExistence(timeout: 10))
        sleep(1)
        shot("04-primeiro-dia")
        app.tabBars.buttons["Rotina"].tap()
        XCTAssertTrue(app.staticTexts["Almoço"].firstMatch.waitForExistence(timeout: 5))
        sleep(1)
        shot("05-rotina")
        app.tabBars.buttons["Resumo"].tap()
        let again = app.buttons["Rever minha rotina"]
        for _ in 0..<4 where !again.exists || !again.isHittable { app.swipeUp() }
        sleep(1)
        again.tap()
        XCTAssertTrue(app.staticTexts["O que entra na sua rotina?"].waitForExistence(timeout: 5))
        sleep(1)
        shot("06-rever")
        app.buttons["Fechar"].tap()
        XCTAssertTrue(app.tabBars.buttons["Hoje"].waitForExistence(timeout: 5))
    }

    /// Contar o dia escrevendo (o simulador não tem voz) e só salvar depois de conferir.
    func testTellTheRoutine() {
        app.launchArguments = ["-uiReset"]
        app.launch()
        app.buttons.containing(NSPredicate(format: "label CONTAINS 'Contar falando'")).firstMatch.tap()
        XCTAssertTrue(app.buttons["Falar"].waitForExistence(timeout: 5))
        sleep(1)
        shot("07-contar")
        let field = app.descendants(matching: .any).matching(NSPredicate(format: "label == 'O seu dia'")).firstMatch
        field.tap()
        field.typeText("Acordo às 6 e meia, trabalho das 9 às 18 de segunda a sexta, almoço ao meio-dia, natação terça às 7 da noite, durmo às 11")
        let done = app.buttons["Conferir"]
        XCTAssertTrue(done.waitForExistence(timeout: 10))
        sleep(1)
        shot("07b-contar-entendeu")
        done.tap()
        XCTAssertTrue(app.staticTexts["Seu dia ficou assim"].waitForExistence(timeout: 5))
        sleep(1)
        shot("07c-contar-conferir")
        app.buttons["Continuar"].tap()
        app.buttons["Começar"].tap()
        allowNotifications()
        XCTAssertTrue(app.navigationBars["Hoje"].waitForExistence(timeout: 10))
        app.tabBars.buttons["Rotina"].tap()
        XCTAssertTrue(app.staticTexts["Trabalho"].firstMatch.waitForExistence(timeout: 5) || app.staticTexts["Almoço"].firstMatch.exists)
        let again = app.buttons["Mudar falando"]
        XCTAssertTrue(again.isHittable)
        shot("07d-rotina-contada")
        again.tap()
        XCTAssertTrue(app.staticTexts["Conte o seu dia"].waitForExistence(timeout: 5))
        app.buttons["Fechar"].tap()

        app.tabBars.buttons["Tarefas"].tap()
        app.buttons["Nova tarefa"].tap()
        let task = app.textFields["O que precisa ser feito?"]
        XCTAssertTrue(task.waitForExistence(timeout: 5))
        task.typeText("Dentista amanhã às 15h")
        XCTAssertTrue(app.buttons["Amanhã · 15:00"].waitForExistence(timeout: 5))
        sleep(1)
        shot("07e-tarefa-dita")
        app.buttons["Adicionar"].tap()
        XCTAssertTrue(app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'Dentista,'")).firstMatch.waitForExistence(timeout: 15))

        // Apagar e desfazer
        let dentist = app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'Dentista,'")).firstMatch
        dentist.swipeLeft()
        app.buttons["Apagar"].tap()
        let undo = app.buttons["Desfazer: Tarefa apagada"]
        XCTAssertTrue(undo.waitForExistence(timeout: 5), "apagar uma tarefa deveria oferecer Desfazer")
        shot("07e2-desfazer")
        undo.tap()
        XCTAssertTrue(dentist.waitForExistence(timeout: 5), "a tarefa apagada deveria voltar")

        // Uma que se repete, e o editor dela
        app.buttons["Nova tarefa"].tap()
        XCTAssertTrue(task.waitForExistence(timeout: 5))
        task.typeText("Pagar aluguel todo dia 5")
        XCTAssertTrue(app.buttons.containing(NSPredicate(format: "label CONTAINS 'Todo mês'")).firstMatch.waitForExistence(timeout: 5))
        app.buttons["Adicionar"].tap()
        let rent = app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'Pagar aluguel,'")).firstMatch
        XCTAssertTrue(rent.waitForExistence(timeout: 15))
        rent.tap()
        XCTAssertTrue(app.staticTexts["Repetir"].waitForExistence(timeout: 5) || app.buttons.containing(NSPredicate(format: "label BEGINSWITH 'Repetir'")).firstMatch.exists)
        sleep(1)
        shot("07f-tarefa-repete")

        // Itens: marcar vale na hora
        let item = app.textFields["Adicionar item"]
        item.tap()
        item.typeText("Separar o boleto\n")
        let check = app.buttons["Marcar Separar o boleto"]
        XCTAssertTrue(check.waitForExistence(timeout: 5))
        check.tap()
        XCTAssertTrue(app.buttons["Desmarcar Separar o boleto"].waitForExistence(timeout: 5))
        shot("07f2-tarefa-itens")

        // Anotar algo nela e começar o timer ali mesmo
        app.descendants(matching: .any).matching(NSPredicate(format: "placeholderValue == 'Anotações'")).firstMatch.tap()
        app.typeText("Código de barras no e-mail")
        let start = app.buttons["Iniciar timer"]
        for _ in 0..<3 where !(start.exists && start.isHittable) { app.swipeUp(velocity: .slow) }
        start.tap()
        XCTAssertTrue(app.buttons["Iniciar"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Pagar aluguel"].exists, "o timer já sabe qual é a tarefa")
        shot("07g-tarefa-tempo")
        app.buttons["Iniciar"].tap()
        XCTAssertTrue(app.buttons["Pausar"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Desmarcar Separar o boleto"].exists)
        XCTAssertTrue(app.buttons.containing(NSPredicate(format: "label CONTAINS 'Código de barras'")).firstMatch.exists, "as anotações ficam à vista")
        sleep(1)
        shot("07h-tarefa-timer")
    }

    func testDailyFlow() {
        app.launchArguments = ["-uiReset", "-uiDemo"]
        app.launch()
        let water = app.buttons["Registrar 250 mililitros de água"].firstMatch
        XCTAssertTrue(water.waitForExistence(timeout: 10))
        shot("10-hoje")
        water.tap()
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label CONTAINS '1 L de'")).firstMatch.waitForExistence(timeout: 5)
            || (water.value as? String)?.contains("1 L de") == true)

        app.tabBars.buttons["Tarefas"].tap()
        app.buttons["Nova tarefa"].tap()
        let field = app.textFields["O que precisa ser feito?"]
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.typeText("Ligar para o cliente")
        shot("11-nova-tarefa")
        app.buttons["Adicionar"].tap()
        XCTAssertTrue(app.buttons["Ligar para o cliente"].waitForExistence(timeout: 15))
        shot("12-tarefas")

        app.tabBars.buttons["Rotina"].tap()
        XCTAssertTrue(app.buttons["Novo bloco"].waitForExistence(timeout: 5))
        shot("13-rotina")
        assertBrandColor(app.buttons["Novo bloco"])
        // A lista passa por trás dos botões de baixo: rola até o bloco ficar acima deles, como uma pessoa faria.
        let workout = app.staticTexts["Treino A"].firstMatch
        for _ in 0..<4 where !workout.exists || workout.frame.maxY > app.buttons["Novo bloco"].frame.minY { app.swipeUp(velocity: .slow); sleep(1) }
        shot("13b-rotina-fim")
        workout.tap()
        XCTAssertTrue(app.buttons["Salvar"].waitForExistence(timeout: 5))
        shot("14-editar-bloco")
        app.buttons["Salvar"].tap()
        sleep(1)
        openTab("Resumo")
        sleep(1)
        shot("15-resumo")

        app.tabBars.buttons["Hoje"].tap()
        app.buttons["Iniciar Estudo"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Concluir"].waitForExistence(timeout: 5))
        sleep(1)
        shot("16-timer")
        app.swipeDown(velocity: .fast)
        sleep(1)
        shot("17-timer-na-barra")

        // Ilha Dinâmica fora do app.
        XCUIDevice.shared.press(.home)
        sleep(6)
        shot("20-ilha-compacta")
        expandIsland(until: "Pausar", tries: 10) // o simulador lento leva mais de um minuto para mostrar a Ilha
        shot("21-ilha-expandida")
        let pause = springboard.buttons["Pausar"]
        XCTAssertTrue(pause.waitForExistence(timeout: 5), "a Ilha deveria mostrar os controles da sessão")
        pause.tap()
        sleep(2)
        shot("22-ilha-apos-pausar")
        let resume = springboard.buttons["Continuar"]
        // O simulador lento chega a levar mais de 20 s para entregar o toque, e a Ilha pode recolher nesse meio-tempo.
        let limit = Date().addingTimeInterval(90)
        var tappedAgain = false
        while !resume.waitForExistence(timeout: 8), Date() < limit {
            if !pause.exists { expandIsland() }
            // Como uma pessoa faria: se nada mudou em 45 s, toca de novo (pausar duas vezes não desfaz a pausa).
            if !tappedAgain, limit.timeIntervalSinceNow < 45, pause.exists { tappedAgain = true; pause.tap(); shot("22b-segundo-toque") }
        }
        shot("23-ilha-conferida")
        let islandUpdated = resume.exists

        // Central de Notificações usa a mesma apresentação da tela bloqueada.
        springboard.coordinate(withNormalizedOffset: .init(dx: 0.5, dy: 0.6)).tap()
        sleep(1)
        springboard.coordinate(withNormalizedOffset: .init(dx: 0.1, dy: 0.0))
            .press(forDuration: 0.1, thenDragTo: springboard.coordinate(withNormalizedOffset: .init(dx: 0.1, dy: 0.8)))
        sleep(2)
        shot("23b-tela-bloqueada")

        app.activate()
        let paused = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Pausado'")).firstMatch
        XCTAssertTrue(paused.waitForExistence(timeout: 10), "o app deveria refletir a pausa feita na Ilha")
        XCTAssertTrue(islandUpdated, "a Ilha deveria mostrar Continuar depois da pausa")
        shot("24-app-apos-ilha")
        if !app.buttons["Concluir"].exists { paused.tap() }
        app.buttons["Concluir"].tap()
        sleep(1)
        shot("25-estudo-feito")
        let past = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Resolvidos'")).firstMatch
        for _ in 0..<4 where !past.exists { app.swipeUp() }
        XCTAssertTrue(past.exists, "o estudo concluído deveria ir para Resolvidos")
    }

    /// O atalho ainda não existe: o timer precisa começar do mesmo jeito e o app, dizer o que falta.
    func testFocusByActivity() {
        app.launchArguments = ["-uiReset", "-uiDemo", "-uiFoco"]
        app.launch()
        XCTAssertTrue(app.tabBars.buttons["Resumo"].waitForExistence(timeout: 10))
        app.tabBars.buttons["Resumo"].tap()
        let link = app.buttons["Foco por atividade"]
        for _ in 0..<4 where !link.exists || link.frame.maxY > app.tabBars.firstMatch.frame.minY - 80 { app.swipeUp(velocity: .slow); sleep(1) }
        link.tap()
        XCTAssertTrue(app.navigationBars["Foco por atividade"].waitForExistence(timeout: 5))
        sleep(1)
        shot("80-foco-lista")
        app.buttons.containing(NSPredicate(format: "label CONTAINS 'Trabalho'")).firstMatch.tap()
        XCTAssertTrue(app.navigationBars["Foco em Trabalho"].waitForExistence(timeout: 5))
        sleep(1)
        shot("81-foco-guia")
        app.swipeUp()
        sleep(1)
        shot("82-foco-guia-fim")
        XCTAssertTrue(app.buttons["Testar"].isHittable, "o teste precisa ficar acima da barra")

        app.terminate()
        app.launch()
        let start = app.buttons["Iniciar Estudo"].firstMatch
        XCTAssertTrue(start.waitForExistence(timeout: 10))
        start.tap()
        let shortcuts = XCUIApplication(bundleIdentifier: "com.apple.shortcuts")
        XCTAssertTrue(shortcuts.wait(for: .runningForeground, timeout: 30), "o app Atalhos deveria ser chamado")
        sleep(5)
        shot("83-atalho-que-falta")
        app.activate()
        let ok = app.alerts.buttons["OK"]
        if ok.waitForExistence(timeout: 8) { shot("84-aviso"); ok.tap() }
        XCTAssertTrue(app.buttons["Ligar o Foco"].waitForExistence(timeout: 10), "sem o Foco ligado, o timer oferece ligar")
        XCTAssertTrue(app.buttons["Pausar"].exists, "o timer já corre")
        sleep(1)
        shot("85-timer-sem-foco")
        XCTAssertTrue(app.buttons["Concluir"].firstMatch.isHittable)
    }

    /// Outra pasta no lugar da nuvem, com a rotina de um computador.
    func testSyncThroughAFolder() {
        app.launchArguments = ["-uiReset", "-uiDemo", "-uiNuvem"]
        app.launch()
        XCTAssertTrue(app.tabBars.buttons["Resumo"].waitForExistence(timeout: 10))
        app.tabBars.buttons["Resumo"].tap()
        let link = app.buttons["Sincronizar aparelhos"]
        for _ in 0..<5 where !link.exists || link.frame.maxY > app.tabBars.firstMatch.frame.minY - 80 { app.swipeUp(velocity: .slow); sleep(1) }
        link.tap()
        XCTAssertTrue(app.buttons["Escolher a pasta"].waitForExistence(timeout: 5))
        shot("90-sincronizar")
        app.buttons["Pasta de teste"].tap()
        let join = app.buttons["Juntar as duas"]
        XCTAssertTrue(join.waitForExistence(timeout: 10))
        shot("91-sincronizar-pergunta")
        join.tap()
        XCTAssertTrue(app.staticTexts["Com PC"].waitForExistence(timeout: 15))
        shot("92-sincronizando")
        app.navigationBars.buttons.firstMatch.tap()
        openTab("Rotina")
        let violin = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Violão'")).firstMatch
        for _ in 0..<5 where !violin.exists { app.swipeUp(); sleep(1) }
        XCTAssertTrue(violin.exists, "o bloco do computador precisa chegar ao iPhone")
        XCTAssertEqual(app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Treino A'")).count > 0, true)
        shot("93-rotina-junta")

        // Outra pessoa, com uma rodada de foco que acabou de acabar: pausa e mais uma.
        app.terminate()
        app.launchArguments = ["-uiReset", "-uiDemo", "-uiFim", "-uiCopias"]
        app.launchEnvironment["TZ"] = zone(hour: 12) // de madrugada, uma rodada antiga já seria de ontem
        app.launch()
        let over = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Tempo concluído'")).firstMatch
        XCTAssertTrue(over.waitForExistence(timeout: 10))
        over.tap()
        let rest = app.buttons["Pausa de 5 minutos e mais uma rodada"]
        XCTAssertTrue(rest.waitForExistence(timeout: 5))
        shot("94-fim-da-rodada")
        rest.tap()
        XCTAssertTrue(app.buttons["Continuar"].waitForExistence(timeout: 5))
        sleep(1)
        shot("95-pausa")
        // A barra atrás da folha também tem um "Continuar".
        let resume = app.buttons.matching(identifier: "Continuar").allElementsBoundByIndex.first { $0.isHittable }
        XCTAssertNotNil(resume)
        resume?.tap()
        XCTAssertTrue(app.buttons["Pausar"].waitForExistence(timeout: 5))

        // A cópia de ontem ainda não tinha a pausa: voltar para ela, e desfazer.
        app.swipeDown(velocity: .fast)
        openTab("Resumo")
        let backup = app.buttons["Backup"]
        for _ in 0..<5 where !backup.exists || backup.frame.maxY > app.tabBars.firstMatch.frame.minY - 80 { app.swipeUp(velocity: .slow); sleep(1) }
        backup.tap()
        let copies = app.buttons.matching(NSPredicate(format: "label MATCHES '(Segunda|Terça|Quarta|Quinta|Sexta|Sábado|Domingo).* de .*'"))
        XCTAssertTrue(copies.firstMatch.waitForExistence(timeout: 5))
        XCTAssertEqual(copies.count, 2)
        shot("96-copias")
        copies.firstMatch.tap()
        let replace = app.buttons["Substituir"]
        XCTAssertTrue(replace.waitForExistence(timeout: 5))
        sleep(1)
        shot("97-copias-pergunta")
        replace.tap()
        let undo = app.buttons.matching(NSPredicate(format: "label CONTAINS 'Desfazer'")).firstMatch
        XCTAssertTrue(undo.waitForExistence(timeout: 5))
        shot("98-copias-desfazer")
        undo.tap()
    }

    func testDarkAndLargeText() {
        app.launchArguments = ["-uiReset", "-uiDia", "-uiDark", "-uiExpira"]
        app.launchEnvironment["TZ"] = zone(hour: 20)
        app.launch()
        sleep(2)
        shot("30-hoje-escuro")
        app.tabBars.buttons["Resumo"].tap()
        sleep(1)
        shot("31-resumo-escuro")
        app.buttons["Ver as últimas 4 semanas"].tap()
        XCTAssertTrue(app.staticTexts["Seu ritmo"].waitForExistence(timeout: 5))
        sleep(1)
        shot("31b-quatro-semanas")
        let days = app.buttons.matching(NSPredicate(format: "label CONTAINS 'por cento' OR label CONTAINS 'sem registro' OR label CONTAINS 'folga'"))
        // Hoje e os dias sem registro não abrem nada, então não são botões; mas todos aparecem e são lidos.
        let shown = app.descendants(matching: .any).matching(NSPredicate(format: "label MATCHES '[0-9]{2}: .*'")).allElementsBoundByIndex.map(\.label)
        XCTAssertEqual(Set(shown).count, 28, "as quatro semanas inteiras")
        // Treina sempre 70 min depois do marcado: aceitar a hora de sempre, e desfazer
        let accept = app.buttons["Mudar Treino para 19:10"]
        for _ in 0..<5 where !accept.exists || !accept.isHittable { app.swipeUp(velocity: .slow); sleep(1) }
        shot("31b2-hora-de-sempre")
        accept.tap()
        let undo = app.buttons["Desfazer: Treino às 19:10"]
        XCTAssertTrue(undo.waitForExistence(timeout: 5))
        XCTAssertFalse(accept.exists, "depois de aceitar, a sugestão sai")
        shot("31b3-aceita")
        undo.tap()
        XCTAssertTrue(accept.waitForExistence(timeout: 5), "desfazer traz a hora antiga de volta")
        for _ in 0..<5 where !days.firstMatch.isHittable { app.swipeDown(); sleep(1) }
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'por cento'")).firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Água"].waitForExistence(timeout: 5))
        sleep(1)
        shot("31c-dia-passado")
        app.terminate()
        app.launchArguments = ["-uiReset", "-uiDemo", "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityL"]
        app.launch()
        sleep(2)
        shot("32-hoje-texto-grande")
        app.buttons["Iniciar Estudo"].firstMatch.tap()
        sleep(2)
        shot("33-timer-texto-grande")
    }

    /// O mesmo dia visto em quatro horários.
    func testDayThroughTheHours() {
        app.launchArguments = ["-uiReset", "-uiDia"]
        for hour in [7, 12, 18, 22] {
            app.launchEnvironment["TZ"] = zone(hour: hour)
            app.launch()
            sleep(2)
            shot("4\(hour / 6)-dia-\(hour)h")
            if hour == 7 {
                // Só aparece em feriado; a regra é testada no Core.
                let holiday = app.buttons.matching(NSPredicate(format: "label ENDSWITH 'tirar o trabalho de hoje'")).firstMatch
                if holiday.exists {
                    holiday.tap()
                    let back = app.buttons["Voltar com o trabalho de hoje"]
                    XCTAssertTrue(back.waitForExistence(timeout: 5))
                    shot("59-feriado")
                    back.tap()
                    XCTAssertTrue(holiday.waitForExistence(timeout: 5))
                }
            }
            if hour == 18 {
                app.buttons["Iniciar Treino"].firstMatch.tap()
                XCTAssertTrue(app.buttons["Descanso"].waitForExistence(timeout: 5))
                app.buttons["Descanso"].tap()
                sleep(1)
                shot("45-treino-descanso")
                app.buttons["Carga de supino: sem registro"].tap()
                app.buttons["Mais 2,5 quilos"].tap()
                sleep(1)
                shot("45b-carga")
                app.buttons["Usar"].tap()
                XCTAssertTrue(app.buttons["Carga de supino: 22,5 kg"].waitForExistence(timeout: 5))
                XCUIDevice.shared.press(.home)
                sleep(5)
                expandIsland(until: "Descanso")
                shot("48-ilha-treino")
                XCTAssertTrue(springboard.buttons["Descanso"].waitForExistence(timeout: 5))
                XCTAssertFalse(springboard.buttons["Concluir"].exists, "Concluir não pode ficar ao lado de Descanso no meio do treino")
            }
            if hour == 22 {
                app.swipeUp()
                sleep(1)
                shot("46-dia-22h-rolado")
                let ask = app.buttons["Como foi o dia?"]
                for _ in 0..<3 where !ask.isHittable { app.swipeDown(velocity: .slow) }
                ask.tap()
                let note = app.textFields["O que deu certo, o que atrapalhou"].exists ? app.textFields["O que deu certo, o que atrapalhou"] : app.textViews.firstMatch
                XCTAssertTrue(note.waitForExistence(timeout: 5))
                note.tap()
                note.typeText("Rendeu bem")
                shot("46b-nota")
                app.buttons["Pronto"].tap()
                XCTAssertTrue(app.buttons["Rendeu bem"].waitForExistence(timeout: 5), "a nota aparece no lugar da pergunta")
                app.swipeDown() // a barra de abas encolhe ao rolar e volta ao subir
                sleep(1)
                app.tabBars.buttons["Resumo"].tap()
                sleep(1)
                shot("47-resumo-semana")
                let work = app.buttons.matching(NSPredicate(format: "label CONTAINS 'Trabalho' AND (label CONTAINS 'min' OR label CONTAINS ' h')")).firstMatch
                work.tap()
                app.buttons["5 h por semana"].tap()
                XCTAssertTrue(app.buttons.matching(NSPredicate(format: "label CONTAINS 'Trabalho' AND label CONTAINS 'de 5 h'")).firstMatch.waitForExistence(timeout: 5))
                shot("47b-objetivo")
            }
            app.terminate()
        }
    }

    /// O dia que não sai como planejado: adiar, folgar e mudar só um dia da semana.
    func testWhenPlansChange() {
        app.launchArguments = ["-uiReset", "-uiDia"]
        app.launchEnvironment["TZ"] = zone(hour: 12)
        app.launch()
        app.tabBars.buttons["Resumo"].tap()
        let news = app.buttons["Novidades"]
        for _ in 0..<5 where !(news.exists && news.isHittable) { app.swipeUp() }
        news.tap()
        XCTAssertTrue(app.buttons["Continuar"].waitForExistence(timeout: 5))
        sleep(1)
        shot("58-novidades")
        app.buttons["Continuar"].tap()
        openTab("Hoje")
        let snack = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Lanche'")).firstMatch
        XCTAssertTrue(snack.waitForExistence(timeout: 10))
        snack.tap()
        XCTAssertTrue(app.buttons["+30 min"].waitForExistence(timeout: 5))
        sleep(1)
        shot("60-bloco")
        app.buttons["+30 min"].tap()
        let moved = app.buttons.matching(NSPredicate(format: "label CONTAINS '16:30' AND label CONTAINS 'só hoje'")).firstMatch
        XCTAssertTrue(moved.waitForExistence(timeout: 5), "adiar deveria mudar o horário só hoje")
        shot("61-adiado")
        // O treino uma hora mais tarde encosta no jantar: os dois andam juntos.
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Treino' AND label CONTAINS '18:00'")).firstMatch.tap()
        XCTAssertTrue(app.buttons["+1 h"].waitForExistence(timeout: 5))
        sleep(1)
        app.buttons["+1 h"].tap()
        XCTAssertTrue(app.buttons["Empurrar também"].waitForExistence(timeout: 5))
        sleep(1)
        shot("61b-empurrar")
        app.buttons["Empurrar também"].tap()
        let dinner = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Jantar' AND label CONTAINS '20:00' AND label CONTAINS 'só hoje'")).firstMatch
        XCTAssertTrue(dinner.waitForExistence(timeout: 5), "o jantar deveria andar junto com o treino")
        shot("61c-empurrado")

        app.tabBars.buttons["Rotina"].tap()
        let lunch = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Almoço' AND label CONTAINS '12:30' AND label CONTAINS 'min'")).firstMatch
        XCTAssertTrue(lunch.waitForExistence(timeout: 5))
        lunch.tap()
        let activity = app.staticTexts["Atividade"].firstMatch
        XCTAssertTrue(activity.waitForExistence(timeout: 5))
        sleep(1)
        XCTAssertLessThan(app.steppers.firstMatch.frame.minY - activity.frame.minY, 360, "a linha Atividade não pode esticar")
        app.steppers.buttons.element(boundBy: 1).tap()
        app.buttons["Salvar"].tap()
        let onlyThisDay = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Só '")).firstMatch
        XCTAssertTrue(onlyThisDay.waitForExistence(timeout: 5), "deveria perguntar se muda só este dia")
        sleep(1)
        shot("62-so-este-dia")
        onlyThisDay.tap()
        XCTAssertTrue(app.staticTexts["50 min"].firstMatch.waitForExistence(timeout: 5))
        sleep(1)
        shot("63-rotina-alterada")
        app.swipeUp()
        app.swipeUp()
        sleep(1)
        shot("63b-rotina-fim")
        XCTAssertLessThan(app.staticTexts["Preparar o amanhã"].firstMatch.frame.maxY, app.buttons["Novo bloco"].frame.minY, "o último bloco tem que sair de trás dos botões")
        app.swipeDown()
        XCTAssertTrue(app.tabBars.buttons["Hoje"].waitForExistence(timeout: 5))

        app.tabBars.buttons["Hoje"].tap()
        let off = app.buttons["Tirar folga"]
        for _ in 0..<5 where !off.exists || !off.isHittable { app.swipeUp() }
        sleep(2) // com a lista ainda em movimento, o toque só a faz parar
        off.tap()
        XCTAssertTrue(app.buttons["Só hoje"].waitForExistence(timeout: 8))
        shot("64-folga-opcoes")
        app.buttons["Só hoje"].tap()
        // Sem os blocos, a lista muda de tamanho e o botão do fim pode ficar fora da tela.
        let back = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Voltar à rotina'")).firstMatch
        _ = back.waitForExistence(timeout: 5)
        for _ in 0..<5 where !back.exists { app.swipeUp() }
        XCTAssertTrue(back.exists, "na folga, deveria dar para voltar à rotina")
        for _ in 0..<3 { app.swipeDown() }
        sleep(1)
        shot("65-folga")

        // Férias com data marcada.
        reach(back)
        back.tap()
        sleep(1)
        reach(off)
        off.tap()
        XCTAssertTrue(app.buttons["Escolher as datas"].waitForExistence(timeout: 8))
        app.buttons["Escolher as datas"].tap()
        XCTAssertTrue(app.buttons["Marcar folga"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH '7 dias. A rotina volta'")).firstMatch.exists)
        sleep(1)
        shot("66-ferias")
        app.buttons["Marcar folga"].tap()
        sleep(1)
        reach(back)
        XCTAssertTrue(back.label.contains("Folga até"), "deveria dizer quando a folga acaba: \(back.label)")
        shot("67-ferias-marcadas")
    }

    /// Notificação real: chega com o app fechado e resolve o item sem abri-lo.
    func testReminderActionMarksDone() {
        app.launchArguments = ["-uiReset", "-uiSoon"]
        app.launch()
        let enable = app.buttons["Ativar lembretes"]
        if enable.waitForExistence(timeout: 5) { enable.tap(); allowNotifications() }
        sleep(2)
        XCUIDevice.shared.press(.home)
        let banner = springboard.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Agora · 10 min'")).firstMatch
        XCTAssertTrue(banner.waitForExistence(timeout: 130), "o lembrete deveria tocar no horário")
        shot("50-notificacao")
        banner.press(forDuration: 1.5)
        let done = springboard.buttons["Feito"]
        XCTAssertTrue(done.waitForExistence(timeout: 8), "a notificação deveria ter o botão Feito")
        shot("51-notificacao-acoes")
        done.tap()
        sleep(3)
        app.activate()
        sleep(1)
        shot("52-marcado-pela-notificacao")
        let count = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS '1 de 1'")).firstMatch
        XCTAssertTrue(count.waitForExistence(timeout: 5), "marcar na notificação deveria valer no app")

        // Segurar o ícone do app
        XCUIDevice.shared.press(.home)
        let icon = springboard.icons["Prumo"]
        XCTAssertTrue(icon.waitForExistence(timeout: 5))
        icon.press(forDuration: 1.5)
        let add = springboard.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Nova tarefa'")).firstMatch
        XCTAssertTrue(add.waitForExistence(timeout: 8), "segurar o ícone deveria oferecer Nova tarefa")
        shot("53-icone")
        add.tap()
        XCTAssertTrue(app.textFields["O que precisa ser feito?"].waitForExistence(timeout: 10))
    }

    /// Fuso em que agora é a hora pedida (sinal invertido, como manda o padrão Etc/GMT).
    private func zone(hour: Int) -> String {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        var offset = hour - utc.component(.hour, from: Date())
        if offset > 12 { offset -= 24 }
        if offset < -12 { offset += 24 }
        return offset == 0 ? "UTC" : "Etc/GMT\(offset > 0 ? "-" : "+")\(abs(offset))"
    }

    /// Existir não basta: um botão transparente passa no toque. Confere se ele aparece na cor da marca.
    private func assertBrandColor(_ button: XCUIElement, line: UInt = #line) {
        guard let image = button.screenshot().image.cgImage else { return XCTFail("sem imagem", line: line) }
        var px = [UInt8](repeating: 0, count: 4)
        let ctx = CGContext(data: &px, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
                            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)
        ctx?.interpolationQuality = .medium
        ctx?.draw(image, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        XCTAssertGreaterThan(Int(px[2]) - Int(px[1]), 50, "botão sem a cor da marca: \(px)", line: line)
    }

    /// O simulador lento às vezes ignora o primeiro toque longo.
    /// Depois de rolar, a barra de abas encolhe; voltar para cima a abre de novo.
    /// Rola até o botão aparecer inteiro, fora de trás da barra de baixo.
    private func reach(_ button: XCUIElement) {
        for _ in 0..<6 where !button.exists || button.frame.isEmpty || button.frame.maxY > app.frame.maxY - 90 { app.swipeUp(velocity: .slow); sleep(1) }
        sleep(1)
        XCTAssertTrue(button.exists)
    }

    private func openTab(_ name: String) {
        let tab = app.tabBars.buttons[name]
        for _ in 0..<5 where !tab.waitForExistence(timeout: 2) { app.swipeDown() }
        XCTAssertTrue(tab.exists, "a aba \(name) deveria voltar ao rolar para cima")
        tab.tap()
    }

    private func expandIsland(until button: String? = nil, tries: Int = 3) {
        for _ in 0..<tries {
            springboard.coordinate(withNormalizedOffset: .init(dx: 0.5, dy: 0.03)).press(forDuration: 1.2)
            guard let button, !springboard.buttons[button].waitForExistence(timeout: 5) else { return }
        }
    }
}
