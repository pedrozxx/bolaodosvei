import Foundation

/// Roda os casos de testdata/pontuacao.tsv, os mesmos do Android (PontuacaoCompartilhadaTest.kt).
/// O workflow build-ios-ipa.yml compila este arquivo junto com Sources/Models.swift, sem simulador:
///   xcrun swiftc -parse-as-library -o pontuacao ios/BolaoDosVei/Sources/Models.swift ios/Tests/PontuacaoCheck.swift
///   ./pontuacao testdata/pontuacao.tsv
@main
struct PontuacaoCheck {
    static func placar(_ texto: Substring) -> (Int, Int) {
        let partes = texto.split(separator: "x").map { Int($0)! }
        return (partes[0], partes[1])
    }

    static func main() throws {
        let caminho = CommandLine.arguments.dropFirst().first ?? "testdata/pontuacao.tsv"
        let texto = try String(contentsOfFile: caminho, encoding: .utf8)
        let tab = Character(UnicodeScalar(UInt8(9)))
        let casos = texto.split(whereSeparator: { $0.isNewline })
            .filter { !$0.hasPrefix("#") && !$0.trimmingCharacters(in: .whitespaces).isEmpty }
            .map { $0.split(separator: tab, omittingEmptySubsequences: false) }
        guard casos.count >= 10 else {
            print("tabela com poucos casos (\(casos.count)): \(caminho)")
            exit(1)
        }

        var erros: [String] = []
        for c in casos {
            guard c.count == 7, let status = MatchStatus(rawValue: c[1].lowercased()) else {
                erros.append("linha mal formada: \(c.first ?? "")")
                continue
            }
            let (casa, fora) = placar(c[2])
            let jogo = Match(
                id: "m1",
                league: .brasileirao,
                homeTeam: TeamInfo(name: "Mandante", shortName: "MAN", colorHex: 0xFF000000),
                awayTeam: TeamInfo(name: "Visitante", shortName: "VIS", colorHex: 0xFFFFFFFF),
                homeScore: casa,
                awayScore: fora,
                status: status,
                minute: 0,
                kickoffTime: "16:00",
                stadium: ""
            )
            var palpite: Prediction? = nil
            if c[3] != "-" {
                let (pc, pf) = placar(c[3])
                palpite = Prediction(matchId: "m1", homeScore: pc, awayScore: pf, isJoker: c[4] == "sim")
            }
            let obtido = (calculatePredictionPoints(match: jogo, prediction: palpite),
                          creditablePredictionPoints(match: jogo, prediction: palpite))
            let esperado = (Int(c[5])!, Int(c[6])!)
            if obtido != esperado {
                erros.append("\(c[0]): esperava \(esperado) (pontos, creditáveis), veio \(obtido)")
            }
        }

        if erros.isEmpty {
            print("pontuação: \(casos.count) casos iguais aos do Android")
        } else {
            erros.forEach { print($0) }
            exit(1)
        }
    }
}
