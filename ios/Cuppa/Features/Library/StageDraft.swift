import SwiftUI

struct StageDraft: Identifiable, Equatable {
    let id = UUID()
    var time: String
    var kind: String
    var label: String
    var instruction: String
    var target: String
    init(_ stage: Stage) {
        time = String(stage.atSeconds)
        kind = stage.kind
        label = stage.label
        instruction = stage.instruction
        target = stage.cumulativeWaterGrams.map { String($0) } ?? ""
    }
    func decoded() throws -> Stage {
        let parts = time.split(separator: ":", omittingEmptySubsequences: false)
        let seconds: Int?
        if parts.count == 2, parts[1].count == 2, let minutes = Int(parts[0]), let remainder = Int(parts[1]), (0...59).contains(remainder), (0...30).contains(minutes) {
            seconds = minutes * 60 + remainder
        } else { seconds = Int(time) }
        guard let seconds else { throw ValidationError(code: "invalid_field", path: "Stage time") }
        let amount = Double(target.replacingOccurrences(of: ",", with: "."))
        if kind == "pour", amount == nil { throw ValidationError(code: "required", path: "Pour target") }
        return Stage(atSeconds: seconds, kind: kind, label: label, instruction: instruction, cumulativeWaterGrams: kind == "pour" ? amount : nil)
    }
}

struct StageEditor: View {
    @Binding var stages: [StageDraft]
    var focus: FocusState<RecipeEditor.Field?>.Binding
    var errors: [RecipeEditor.Field: String]
    var body: some View {
        Section("Pour schedule") {
            ForEach($stages) { $stage in
                VStack(alignment: .leading) {
                    TextField(RecipeCopy.timeHeading + " (seconds or m:ss)", text: $stage.time)
                        .keyboardType(.numbersAndPunctuation)
                        .focused(focus, equals: .stageTime(stage.id))
                    Picker("Stage type", selection: $stage.kind) {
                        Text("Pour").tag("pour")
                        Text(RecipeCopy.actionHeading).tag("action")
                    }
                    TextField("Stage label", text: $stage.label)
                        .focused(focus, equals: .stageLabel(stage.id))
                    TextField("Instruction", text: $stage.instruction, axis: .vertical)
                        .focused(focus, equals: .stageInstruction(stage.id))
                    if stage.kind == "pour" {
                        TextField(RecipeCopy.targetHeading + " (g)", text: $stage.target)
                            .keyboardType(.decimalPad)
                            .focused(focus, equals: .stageTarget(stage.id))
                    } else { Text(RecipeCopy.emptyActions) }
                    if let error = errors[.stageTarget(stage.id)] {
                        Text(error).foregroundStyle(.red).fixedSize(horizontal: false, vertical: true)
                    }
                    HStack {
                        Button("Move up") {
                            if let index = stages.firstIndex(where: { $0.id == stage.id }), index > 0 { stages.swapAt(index, index - 1) }
                        }
                        Button("Move down") {
                            if let index = stages.firstIndex(where: { $0.id == stage.id }), index + 1 < stages.count { stages.swapAt(index, index + 1) }
                        }
                        Button("Remove", role: .destructive) { stages.removeAll { $0.id == stage.id } }.disabled(stages.count == 1)
                    }.buttonStyle(.borderless)
                }
            }
            Button("Add stage") {
                var stage = StageDraft(Stage(atSeconds: 0, kind: "pour", label: "", instruction: "", cumulativeWaterGrams: nil))
                stage.time = ""
                stages.append(stage)
                focus.wrappedValue = .stageTime(stage.id)
            }.disabled(stages.count >= 20)
        }
    }
}
