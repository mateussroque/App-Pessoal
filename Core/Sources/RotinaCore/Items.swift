import Foundation

/// Uma parte de uma tarefa: um item da compra, um passo do relatório.
public struct TaskItem: Codable, Identifiable, Equatable, Sendable {
    public var id: UUID
    public var text: String
    public var done: Bool
    public init(id: UUID = UUID(), text: String, done: Bool = false) { self.id = id; self.text = text; self.done = done }
}

public extension WorkTask {
    /// "2 de 5"; nil sem itens.
    var itemsText: String? { (items?.count).map { "\(items!.count { $0.done }) de \($0)" } }

    /// Como fica ao salvar: sem itens em branco.
    var tidy: WorkTask {
        var t = self
        t.title = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let kept = (items ?? []).compactMap { i -> TaskItem? in
            var i = i
            i.text = i.text.trimmingCharacters(in: .whitespacesAndNewlines)
            return i.text.isEmpty ? nil : i
        }
        t.items = kept.isEmpty ? nil : kept
        return t
    }

    /// Marcar tudo não conclui a tarefa: pode faltar entregar.
    mutating func setItem(_ id: UUID, done: Bool) {
        if let i = items?.firstIndex(where: { $0.id == id }) { items![i].done = done }
    }
}

public extension AppData {
    mutating func setItem(_ id: UUID, of task: UUID, done: Bool) {
        if let i = tasks.firstIndex(where: { $0.id == task }) { tasks[i].setItem(id, done: done) }
    }

    /// Salva só o que a pessoa mudou no editor: o que outro aparelho trouxe nesse meio-tempo continua valendo.
    /// Se a tarefa foi apagada lá, o que foi escrito aqui a traz de volta.
    mutating func saveTask(_ new: WorkTask, from old: WorkTask) {
        guard let i = tasks.firstIndex(where: { $0.id == new.id }) else {
            if new != old { tasks.append(new) }
            return
        }
        if new.title != old.title { tasks[i].title = new.title }
        if new.important != old.important { tasks[i].important = new.important }
        if new.note != old.note { tasks[i].note = new.note }
        // O dia, o horário e a repetição dependem um do outro.
        if (new.dueDay, new.dueMinute) != (old.dueDay, old.dueMinute) || new.repeats != old.repeats {
            tasks[i].dueDay = new.dueDay; tasks[i].dueMinute = new.dueMinute; tasks[i].repeats = new.repeats
        }
        let before = old.items ?? [], after = new.items ?? []
        var items = (tasks[i].items ?? []).filter { here in after.contains { $0.id == here.id } || !before.contains { $0.id == here.id } }
        for item in after {
            guard let was = before.first(where: { $0.id == item.id }) else { items.append(item); continue }
            if was.text != item.text, let k = items.firstIndex(where: { $0.id == item.id }) { items[k].text = item.text }
        }
        tasks[i].items = items.isEmpty ? nil : items
    }
}

/// "Mercado: leite, pão e ovos" → Mercado, com três itens. Sem vírgula é só um título com dois-pontos.
func splitItems(_ title: String) -> (title: String, items: [String])? {
    guard let colon = title.range(of: ": ") else { return nil }
    let name = title[..<colon.lowerBound].trimmingCharacters(in: .whitespaces)
    // "1,5 L" é um número, não dois itens.
    let list = title[colon.upperBound...].replacingOccurrences(of: #"(?<=\d),(?=\d)"#, with: "\u{0}", options: .regularExpression)
    var parts = list.split(separator: ",").map { $0.replacingOccurrences(of: "\u{0}", with: ",") }.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    guard parts.count > 1, !name.isEmpty else { return nil }
    if let and = parts[parts.count - 1].range(of: " e ", options: .backwards) {
        let last = parts.removeLast()
        parts += [String(last[..<and.lowerBound]), String(last[and.upperBound...])]
    } else if parts[parts.count - 1].hasPrefix("e ") { parts[parts.count - 1].removeFirst(2) }
    parts = parts.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }.map { $0.prefix(1).uppercased() + $0.dropFirst() }
    return parts.count > 1 ? (name, parts) : nil
}
