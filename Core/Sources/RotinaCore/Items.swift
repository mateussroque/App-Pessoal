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
}

/// "Mercado: leite, pão e ovos" → Mercado, com três itens. Sem vírgula é só um título com dois-pontos.
func splitItems(_ title: String) -> (title: String, items: [String])? {
    guard let colon = title.range(of: ": ") else { return nil }
    let name = title[..<colon.lowerBound].trimmingCharacters(in: .whitespaces)
    var parts = title[colon.upperBound...].split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    guard parts.count > 1, !name.isEmpty else { return nil }
    if let and = parts[parts.count - 1].range(of: " e ", options: .backwards) {
        let last = parts.removeLast()
        parts += [String(last[..<and.lowerBound]), String(last[and.upperBound...])]
    } else if parts[parts.count - 1].hasPrefix("e ") { parts[parts.count - 1].removeFirst(2) }
    parts = parts.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }.map { $0.prefix(1).uppercased() + $0.dropFirst() }
    return parts.count > 1 ? (name, parts) : nil
}
