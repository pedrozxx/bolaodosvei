import Foundation

/// Roda os casos de testdata/pontuacao.tsv, testdata/jogo-de-ouro.tsv e testdata/sequencia.tsv, os mesmos do Android
/// (PontuacaoCompartilhadaTest.kt). O workflow build-ios-ipa.yml compila este arquivo junto com
/// Sources/Models.swift, sem simulador:
///   xcrun swiftc -parse-as-library -o pontuacao ios/BolaoDosVei/Sources/Models.swift ios/Tests/PontuacaoCheck.swift
///   ./pontuacao testdata/pontuacao.tsv testdata/jogo-de-ouro.tsv testdata/sequencia.tsv
@main
struct PontuacaoCheck {
    static let tab = Character(UnicodeScalar(UInt8(9)))

    static func placar(_ texto: Substring) -> (Int, Int) {
        let partes = texto.split(separator: "x").map { Int($0)! }
        return (partes[0], partes[1])
    }

    static func casos(_ caminho: String, minimo: Int) throws -> [[Substring]] {
        let texto = try String(contentsOfFile: caminho, encoding: .utf8)
        let casos = texto.split(whereSeparator: { $0.isNewline })
            .filter { !$0.hasPrefix("#") && !$0.trimmingCharacters(in: .whitespaces).isEmpty }
            .map { $0.split(separator: tab, omittingEmptySubsequences: false) }
        guard casos.count >= minimo else {
            print("tabela com poucos casos (\(casos.count)): \(caminho)")
            exit(1)
        }
        return casos
    }

    static func jogo(_ id: String, _ status: MatchStatus, casa: Int = 0, fora: Int = 0, dayOffset: Int = 0) -> Match {
        Match(
            id: id,
            league: .brasileirao,
            homeTeam: TeamInfo(name: "Mandante", shortName: "MAN", colorHex: 0xFF000000),
            awayTeam: TeamInfo(name: "Visitante", shortName: "VIS", colorHex: 0xFFFFFFFF),
            homeScore: casa,
            awayScore: fora,
            status: status,
            minute: 0,
            kickoffTime: "16:00",
            stadium: "",
            dayOffset: dayOffset
        )
    }

    static func main() throws {
        let argumentos = Array(CommandLine.arguments.dropFirst())
        let pontuacao = try casos(argumentos.first ?? "testdata/pontuacao.tsv", minimo: 10)
        let ouro = try casos(argumentos.dropFirst().first ?? "testdata/jogo-de-ouro.tsv", minimo: 5)
        let sequencia = try casos(argumentos.dropFirst(2).first ?? "testdata/sequencia.tsv", minimo: 10)

        var erros: [String] = []
        for c in pontuacao {
            guard c.count == 7, let status = MatchStatus(rawValue: c[1].lowercased()) else {
                erros.append("linha mal formada: \(c.first ?? "")")
                continue
            }
            let (casa, fora) = placar(c[2])
            let partida = jogo("m1", status, casa: casa, fora: fora)
            var palpite: Prediction? = nil
            if c[3] != "-" {
                let (pc, pf) = placar(c[3])
                palpite = Prediction(matchId: "m1", homeScore: pc, awayScore: pf, isJoker: c[4] == "sim")
            }
            let obtido = (calculatePredictionPoints(match: partida, prediction: palpite),
                          creditablePredictionPoints(match: partida, prediction: palpite))
            let esperado = (Int(c[5])!, Int(c[6])!)
            if obtido != esperado {
                erros.append("\(c[0]): esperava \(esperado) (pontos, creditáveis), veio \(obtido)")
            }
        }

        for c in ouro {
            guard c.count == 4 else {
                erros.append("linha mal formada: \(c.first ?? "")")
                continue
            }
            var jogos: [Match] = []
            for item in c[2] == "-" ? [] : c[2].split(separator: ",") {
                let partes = item.split(separator: ":")
                guard partes.count == 3, let offset = Int(partes[1]),
                      let status = MatchStatus(rawValue: partes[2].lowercased()) else {
                    erros.append("\(c[0]): jogo mal formado: \(item)")
                    continue
                }
                jogos.append(jogo(String(partes[0]), status, dayOffset: offset))
            }
            let obtido = selectGoldenMatchId(matches: jogos, todayKey: String(c[1])) ?? "-"
            if obtido != c[3] {
                erros.append("\(c[0]): Jogo de Ouro esperava \(c[3]), veio \(obtido)")
            }
        }

        for c in sequencia {
            let lista = { (texto: Substring) -> [Substring] in texto == "-" ? [] : texto.split(separator: ",") }
            let antes = c.count == 8 ? c[1].split(separator: "/").compactMap { Int($0) } : []
            guard antes.count == 5 else {
                erros.append("linha mal formada: \(c.first ?? "")")
                continue
            }
            let hoje = String(c[3])
            var diasComJogo: [String: [String]] = [:]
            for item in lista(c[4]) {
                let partes = item.split(separator: "@")
                diasComJogo[String(partes[1]), default: []].append(String(partes[0]))
            }
            let estado = StreakState(
                currentStreak: antes[0], bestStreak: antes[1], iceShields: antes[2],
                lastPlayedDay: c[2] == "-" ? nil : String(c[2]), frozenDays: antes[3]
            )
            let depois = updateStreakOnPrediction(
                state: estado, todayKey: hoje, matchDays: diasComJogo, predictedIds: Set(lista(c[5]).map(String.init))
            )
            let caixa = streakLootBoxes(mark: antes[4], currentStreak: depois.currentStreak)
            let obtido = "\(depois.currentStreak)/\(depois.bestStreak)/\(depois.iceShields)/\(depois.frozenDays)/\(caixa.mark) \(caixa.boxes)"
            let esperado = "\(c[6]) \(c[7])"
            if obtido != esperado || depois.lastPlayedDay != hoje {
                erros.append("\(c[0]): sequência esperava \(esperado), veio \(obtido) (último dia \(depois.lastPlayedDay ?? "-"))")
            }
        }

        // Largada da semana (+5 pts na loja no 1º palpite): os mesmos casos do WeeklyStartBonusTest.kt do Android.
        if withWeeklyStartBonus(credited: ["401": 10], weekId: "2026-W49") != ["401": 10, "largada_2026-W49": 5]
            || withWeeklyStartBonus(credited: ["401": 10, "largada_2026-W49": 5], weekId: "2026-W49") != nil
            || withWeeklyStartBonus(credited: ["largada_2026-W49": 5], weekId: "2026-W50")?["largada_2026-W50"] != 5 {
            erros.append("largada da semana: não paga os +5 uma vez por semana")
        }

        if erros.isEmpty {
            print("pontuação: \(pontuacao.count) casos, Jogo de Ouro: \(ouro.count) e sequência: \(sequencia.count), iguais aos do Android")
        } else {
            erros.forEach { print($0) }
            exit(1)
        }
    }
}
