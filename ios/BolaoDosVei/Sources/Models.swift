import Foundation
import SwiftUI

// MARK: - Color Hex Helper

extension Color {
    init(argbHex: UInt64) {
        let a = Double((argbHex >> 24) & 0xFF) / 255.0
        let r = Double((argbHex >> 16) & 0xFF) / 255.0
        let g = Double((argbHex >> 8) & 0xFF) / 255.0
        let b = Double(argbHex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a == 0 ? 1.0 : a)
    }

    init(rgbHex: UInt32, opacity: Double = 1.0) {
        let r = Double((rgbHex >> 16) & 0xFF) / 255.0
        let g = Double((rgbHex >> 8) & 0xFF) / 255.0
        let b = Double(rgbHex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: opacity)
    }
}

// MARK: - Leagues (7 Verified ESPN Slugs)

enum League: String, CaseIterable, Identifiable, Codable {
    case brasileirao = "brasileirao"
    case premierLeague = "premier_league"
    case laLiga = "la_liga"
    case championsLeague = "champions_league"
    case libertadores = "libertadores"
    case copaDoBrasil = "copa_do_brasil"
    case sulAmericana = "sul_americana"

    var id: String { rawValue }

    /// Pontos corridos: uma tabela só, que vale a temporada inteira. Copa tem grupos e mata-mata,
    /// e a ESPN devolve a fase de grupos até na final: posição de lá no card do palpite engana.
    var isRoundRobin: Bool { self == .brasileirao || self == .premierLeague || self == .laLiga }

    var displayName: String {
        switch self {
        case .brasileirao: return "Brasileirão Série A"
        case .premierLeague: return "Premier League"
        case .laLiga: return "La Liga"
        case .championsLeague: return "UEFA Champions League"
        case .libertadores: return "CONMEBOL Libertadores"
        case .copaDoBrasil: return "Copa do Brasil"
        case .sulAmericana: return "CONMEBOL Sul-Americana"
        }
    }

    var shortName: String {
        switch self {
        case .brasileirao: return "Brasileirão"
        case .premierLeague: return "Premier"
        case .laLiga: return "La Liga"
        case .championsLeague: return "Champions"
        case .libertadores: return "Libertadores"
        case .copaDoBrasil: return "Copa BR"
        case .sulAmericana: return "Sul-Americana"
        }
    }

    var country: String {
        switch self {
        case .brasileirao, .copaDoBrasil: return "Brasil"
        case .premierLeague: return "Inglaterra"
        case .laLiga: return "Espanha"
        case .championsLeague: return "Europa"
        case .libertadores, .sulAmericana: return "América do Sul"
        }
    }

    var espnSlug: String {
        switch self {
        case .brasileirao: return "bra.1"
        case .premierLeague: return "eng.1"
        case .laLiga: return "esp.1"
        case .championsLeague: return "uefa.champions"
        case .libertadores: return "conmebol.libertadores"
        case .copaDoBrasil: return "bra.copa_do_brazil"
        case .sulAmericana: return "conmebol.sudamericana"
        }
    }

    var badgeTag: String {
        switch self {
        case .brasileirao: return "BRA"
        case .premierLeague: return "ING"
        case .laLiga: return "ESP"
        case .championsLeague: return "UCL"
        case .libertadores: return "LIB"
        case .copaDoBrasil: return "CDB"
        case .sulAmericana: return "SUL"
        }
    }

    var accentColorHex: UInt64 {
        switch self {
        case .brasileirao: return 0xFF00E676
        case .premierLeague: return 0xFFA78BFA
        case .laLiga: return 0xFFFF6B6B
        case .championsLeague: return 0xFF38BDF8
        case .libertadores: return 0xFFF59E0B
        case .copaDoBrasil: return 0xFF22C55E
        case .sulAmericana: return 0xFF06B6D4
        }
    }

    var accentColor: Color {
        Color(argbHex: accentColorHex)
    }
}

// MARK: - Match & Standings Models

enum MatchStatus: String, Codable {
    case scheduled
    case live
    case halftime
    case finished
}

enum MatchDayFilter: String, CaseIterable, Identifiable {
    case past = "Anteriores"
    case today = "Hoje"
    case tomorrow = "Amanhã"
    case upcoming = "Próximos"

    var id: String { rawValue }
    var label: String { rawValue }
}

extension Array where Element == StandingRow {
    /// Linha de um time do jogo na classificação, pelo nome (placar e tabela usam o mesmo shortDisplayName da ESPN).
    /// Sem casar pela sigla: em copa com grupos, a sigla de outro clube mostraria a posição errada.
    func row(for team: TeamInfo) -> StandingRow? {
        first { $0.teamName.caseInsensitiveCompare(team.name) == .orderedSame }
    }
}

struct TeamInfo: Codable, Hashable {
    let name: String
    let shortName: String
    let colorHex: UInt64
    let logoUrl: String

    init(name: String, shortName: String, colorHex: UInt64, logoUrl: String = "") {
        self.name = name
        self.shortName = shortName
        self.colorHex = colorHex
        self.logoUrl = logoUrl
    }
}

struct Match: Identifiable, Codable, Hashable {
    let id: String
    let league: League
    let homeTeam: TeamInfo
    let awayTeam: TeamInfo
    let homeScore: Int
    let awayScore: Int
    let status: MatchStatus
    let minute: Int
    let kickoffTime: String
    let stadium: String
    let lastScorer: String?
    let isLiveApi: Bool
    let dayOffset: Int
    let dateLabel: String
    /// Horário marcado do jogo vindo da ESPN; nil = desconhecido.
    let kickoffDate: Date?
    /// Adiado ou cancelado: a ESPN manda "post" sem completed=true (e a hora antiga continua no jogo).
    let postponed: Bool

    init(
        id: String,
        league: League,
        homeTeam: TeamInfo,
        awayTeam: TeamInfo,
        homeScore: Int,
        awayScore: Int,
        status: MatchStatus,
        minute: Int,
        kickoffTime: String,
        stadium: String,
        lastScorer: String? = nil,
        isLiveApi: Bool = false,
        dayOffset: Int = 0,
        dateLabel: String = "Hoje",
        kickoffDate: Date? = nil,
        postponed: Bool = false
    ) {
        self.id = id
        self.league = league
        self.homeTeam = homeTeam
        self.awayTeam = awayTeam
        self.homeScore = homeScore
        self.awayScore = awayScore
        self.status = status
        self.minute = minute
        self.kickoffTime = kickoffTime
        self.stadium = stadium
        self.lastScorer = lastScorer
        self.isLiveApi = isLiveApi
        self.dayOffset = dayOffset
        self.dateLabel = dateLabel
        self.kickoffDate = kickoffDate
        self.postponed = postponed
    }

    var isLiveNow: Bool {
        status == .live || status == .halftime
    }
}

struct StandingRow: Identifiable, Hashable {
    var id: String { "\(position)_\(shortName)_\(teamName)" }
    let position: Int
    let teamName: String
    let shortName: String
    let colorHex: UInt64
    let logoUrl: String
    let played: Int
    let won: Int
    let drawn: Int
    let lost: Int
    let goalsFor: Int
    let goalsAgainst: Int
    let points: Int

    var goalDifference: Int { goalsFor - goalsAgainst }
}

// MARK: - Prediction & Scoring

struct Prediction: Codable, Hashable {
    let matchId: String
    let homeScore: Int
    let awayScore: Int
    let isJoker: Bool

    init(matchId: String, homeScore: Int, awayScore: Int, isJoker: Bool = false) {
        self.matchId = matchId
        self.homeScore = homeScore
        self.awayScore = awayScore
        self.isJoker = isJoker
    }
}

/// Status do jogo a partir da ESPN. "post" sozinho não quer dizer encerrado: jogo adiado ou cancelado vem
/// como "post" com completed=false e placar 0x0, e antes virava .finished e pagava pontos. Igual em Models.kt.
func espnMatchStatus(state: String, detail: String, completed: Bool) -> MatchStatus {
    if state == "in" && detail.localizedCaseInsensitiveContains("HT") { return .halftime }
    if state == "in" { return .live }
    if state == "post" && completed { return .finished }
    return .scheduled
}

/// Filtro "Anteriores": dos encerrados (fetchPastMatches só traz esses), os que você palpitou, do mais recente para o mais antigo.
/// Igual a pastPredictionHistory em Models.kt.
func pastPredictionHistory(_ past: [Match], predictions: [String: Prediction]) -> [Match] {
    past.filter { predictions[$0.id] != nil }
        .sorted { ($0.dayOffset, $0.kickoffTime) > ($1.dayOffset, $1.kickoffTime) }
}

/// Exact parity with Android `calculatePredictionPoints`:
/// - 10 pts: exact scoreline
/// - 7 pts: correct outcome + exact goal difference
/// - 5 pts: correct outcome (win/draw/loss)
/// - 0 pts: miss or match still scheduled
/// - x2 multiplier when `prediction.isJoker` is true
func calculatePredictionPoints(match: Match, prediction: Prediction?) -> Int {
    guard let prediction = prediction, match.status != .scheduled else {
        return 0
    }
    let base: Int
    if prediction.homeScore == match.homeScore && prediction.awayScore == match.awayScore {
        base = 10
    } else {
        let actualDiff = match.homeScore - match.awayScore
        let predDiff = prediction.homeScore - prediction.awayScore
        let sameOutcome = (actualDiff > 0 && predDiff > 0) ||
            (actualDiff < 0 && predDiff < 0) ||
            (actualDiff == 0 && predDiff == 0)
        if !sameOutcome {
            base = 0
        } else {
            base = (actualDiff == predDiff) ? 7 : 5
        }
    }
    return prediction.isJoker ? base * 2 : base
}

/// Pontos que já podem virar crédito permanente na loja: só com o jogo encerrado (placar parcial ainda muda).
func creditablePredictionPoints(match: Match, prediction: Prediction?) -> Int {
    match.status == .finished ? calculatePredictionPoints(match: match, prediction: prediction) : 0
}

// MARK: - User, Friends & Stats

/// Palpite fecha no apito inicial: pelo status OU pela hora marcada. Sem a hora, um status velho em
/// memória (app que ainda não atualizou) deixava palpitar com o jogo rolando. Igual em Models.kt.
func isPredictionLocked(match: Match, now: Date = Date()) -> Bool {
    match.status != .scheduled || (match.kickoffDate.map { now >= $0 } ?? false)
}

/// Coringa é um por dia. Se o do dia já está num jogo que começou (pelo status OU pela hora, como o palpite),
/// ele não muda de lugar: aquele jogo pode já ter pago o 2x na loja (o crédito não volta atrás), e trocar o
/// Coringa de lugar vendo o jogo rolar não vale. Só o jogo adiado (`postponed`, dito pela ESPN) e ainda agendado
/// solta o Coringa: fica com a hora antiga e não paga nada. Adiado tratado como encerrado (sem a correção do jogo
/// adiado) já pagou o 2x, então segura.
/// Devolve o jogo que segura o Coringa, ou nil se ele pode ir para `targetId`. Igual em Models.kt.
func lockedJokerOfDay(targetId: String, sameDay: [Match], predictions: [String: Prediction], now: Date = Date()) -> Match? {
    sameDay.first {
        let postponedAndUnpaid = $0.postponed && $0.status == .scheduled
        return $0.id != targetId && predictions[$0.id]?.isJoker == true && !postponedAndUnpaid && isPredictionLocked(match: $0, now: now)
    }
}

/// Adiado ou cancelado no formato da ESPN: "post" sem completed=true (`completed` nil = campo ausente). Igual em Models.kt.
func espnPostponed(state: String, completed: Bool?) -> Bool {
    state == "post" && completed != true
}

struct UserAccount: Identifiable, Codable, Hashable {
    let id: String
    let name: String
    let email: String
    let password: String
    let avatarColorHex: UInt64
    let favoriteLeague: League
    let avatarImagePath: String?

    init(
        id: String,
        name: String,
        email: String,
        password: String,
        avatarColorHex: UInt64 = 0xFF00C853,
        favoriteLeague: League = .brasileirao,
        avatarImagePath: String? = nil
    ) {
        self.id = id
        self.name = name
        self.email = email
        self.password = password
        self.avatarColorHex = avatarColorHex
        self.favoriteLeague = favoriteLeague
        self.avatarImagePath = avatarImagePath
    }
}

struct FriendBolao: Identifiable, Hashable {
    let id: String
    let name: String
    let subtitle: String
    let avatarColorHex: UInt64
    let predictions: [String: Prediction]
    let isCurrentUser: Bool
    let avatarImagePath: String?
    let avatarPhotoBase64: String?
    let equippedFrameId: String?
    let equippedTitle: String?
    let weeklyPoints: Int
    let weekId: String

    init(
        id: String,
        name: String,
        subtitle: String,
        avatarColorHex: UInt64,
        predictions: [String: Prediction],
        isCurrentUser: Bool = false,
        avatarImagePath: String? = nil,
        avatarPhotoBase64: String? = nil,
        equippedFrameId: String? = nil,
        equippedTitle: String? = nil,
        weeklyPoints: Int = 0,
        weekId: String = ""
    ) {
        self.id = id
        self.name = name
        self.subtitle = subtitle
        self.avatarColorHex = avatarColorHex
        self.predictions = predictions
        self.isCurrentUser = isCurrentUser
        self.avatarImagePath = avatarImagePath
        self.avatarPhotoBase64 = avatarPhotoBase64
        self.equippedFrameId = equippedFrameId
        self.equippedTitle = equippedTitle
        self.weeklyPoints = weeklyPoints
        self.weekId = weekId
    }
}

// MARK: - Weekly Cycle, Oracle, Club Themes & Notifications

struct WeeklyRankingEntry: Identifiable, Codable, Hashable {
    var id: String { userId }
    let userId: String
    let name: String
    let avatarColorHex: UInt64
    let avatarPhotoBase64: String?
    let equippedFrameId: String?
    let points: Int
    let exactHits: Int

    init(
        userId: String,
        name: String,
        avatarColorHex: UInt64,
        avatarPhotoBase64: String? = nil,
        equippedFrameId: String? = nil,
        points: Int,
        exactHits: Int = 0
    ) {
        self.userId = userId
        self.name = name
        self.avatarColorHex = avatarColorHex
        self.avatarPhotoBase64 = avatarPhotoBase64
        self.equippedFrameId = equippedFrameId
        self.points = points
        self.exactHits = exactHits
    }
}

struct LastWeekResult: Codable, Hashable {
    let weekId: String
    let weekLabel: String
    let entries: [WeeklyRankingEntry]
}

struct MatchOracle: Hashable {
    let homeWinPct: Int
    let drawPct: Int
    let awayWinPct: Int
    let favorite: String
}

/// Zero-network pre-match probability model derived from ESPN standings rank & goal difference.
/// Always sums to 100%, with a balanced fallback (42 / 28 / 30) when standings are unavailable.
func computeMatchOracle(match: Match, standings: [StandingRow]) -> MatchOracle {
    let homeRow = standings.first {
        $0.shortName.caseInsensitiveCompare(match.homeTeam.shortName) == .orderedSame ||
        $0.teamName.localizedCaseInsensitiveContains(match.homeTeam.name) ||
        match.homeTeam.name.localizedCaseInsensitiveContains($0.teamName)
    }
    let awayRow = standings.first {
        $0.shortName.caseInsensitiveCompare(match.awayTeam.shortName) == .orderedSame ||
        $0.teamName.localizedCaseInsensitiveContains(match.awayTeam.name) ||
        match.awayTeam.name.localizedCaseInsensitiveContains($0.teamName)
    }

    guard let h = homeRow, let a = awayRow else {
        return MatchOracle(
            homeWinPct: 42,
            drawPct: 28,
            awayWinPct: 30,
            favorite: match.homeTeam.shortName
        )
    }

    let tableSize = max(Double(standings.count), 10.0)
    let homeStrength = (tableSize - Double(h.position) + 1.0) * 1.4 + Double(h.goalDifference) * 0.35 + 2.2
    let awayStrength = (tableSize - Double(a.position) + 1.0) * 1.4 + Double(a.goalDifference) * 0.35
    let delta = homeStrength - awayStrength

    let drawRaw = max(16.0, min(34.0, 29.0 - abs(delta) * 0.65))
    let remaining = 100.0 - drawRaw
    let homeShare = 1.0 / (1.0 + exp(-delta * 0.14))
    let homePct = max(12, min(78, Int((remaining * homeShare).rounded())))
    let drawPct = Int(drawRaw.rounded())
    let awayPct = max(10, 100 - homePct - drawPct)
    let adjustedHome = 100 - drawPct - awayPct

    let fav: String
    if adjustedHome >= awayPct + 4 {
        fav = match.homeTeam.shortName
    } else if awayPct >= adjustedHome + 4 {
        fav = match.awayTeam.shortName
    } else {
        fav = "Equilibrado"
    }

    return MatchOracle(
        homeWinPct: adjustedHome,
        drawPct: drawPct,
        awayWinPct: awayPct,
        favorite: fav
    )
}

struct NotificationSettings: Hashable {
    var enabledLeagues: [League: Bool]

    init(enabledLeagues: [League: Bool] = Dictionary(uniqueKeysWithValues: League.allCases.map { ($0, true) })) {
        self.enabledLeagues = enabledLeagues
    }

    func isEnabled(_ league: League) -> Bool {
        enabledLeagues[league] ?? true
    }
}

struct UserStats: Hashable {
    var exactHits: Int = 0
    var outcomeHits: Int = 0
    var totalEvaluated: Int = 0
    var currentStreak: Int = 0
    var accuracyPercent: Int = 0
}

struct DailyChallenge: Identifiable, Hashable {
    let id: String
    let title: String
    let description: String
    let rewardPoints: Int
    let progress: Int
    let target: Int
    let claimed: Bool

    var isCompleted: Bool { progress >= target }
}

// MARK: - Chat

extension Array where Element == ChatMessage {
    /// Últimas 100 mensagens em ordem, sem id repetido (o ForEach do chat usa o id como identidade). Igual ao
    /// recentUniqueChat do Android: descarta o id repetido ANTES de ordenar, e fica a primeira cópia na ordem
    /// em que o servidor guardou, porque o horário vem do cliente e pode ser forjado para passar na frente.
    func recentUniqueChat() -> [ChatMessage] {
        var seen = Set<String>()
        return Array(filter { seen.insert($0.id).inserted }.sorted { $0.timestampMillis < $1.timestampMillis }.suffix(100))
    }
}

/// Conversa = lista do servidor + as minhas que ainda não apareceram nela (outbox); a cópia do servidor vence
/// pelo id. `arrived` = ids do outbox que o servidor já mostra, os únicos que saem do outbox (o "ok" do POST
/// pode chegar antes de uma busca velha, e um POST que estourou o tempo pode ter chegado). Igual ao Android.
func mergeChatOutbox(_ remote: [ChatMessage], _ outbox: [ChatMessage]) -> (messages: [ChatMessage], arrived: Set<String>) {
    let remoteIds = Set(remote.map { $0.id })
    return ((remote + outbox).recentUniqueChat(), Set(outbox.map { $0.id }.filter { remoteIds.contains($0) }))
}

struct ChatMessage: Identifiable, Codable, Hashable {
    let id: String
    let senderId: String
    let senderName: String
    let senderAvatarColorHex: UInt64
    let senderTitle: String?
    let senderFlair: String?
    let text: String
    let timestampMillis: Int64
    let isCurrentUser: Bool

    init(
        id: String,
        senderId: String,
        senderName: String,
        senderAvatarColorHex: UInt64,
        senderTitle: String? = nil,
        senderFlair: String? = nil,
        text: String,
        timestampMillis: Int64,
        isCurrentUser: Bool = false
    ) {
        self.id = id
        self.senderId = senderId
        self.senderName = senderName
        self.senderAvatarColorHex = senderAvatarColorHex
        self.senderTitle = senderTitle
        self.senderFlair = senderFlair
        self.text = text
        self.timestampMillis = timestampMillis
        self.isCurrentUser = isCurrentUser
    }
}

// MARK: - Shop

enum ShopCategory: String, CaseIterable, Codable {
    case avatarFrame = "Molduras"
    case titleBadge = "Títulos"
    case chatFlair = "Chat VIP"
    case powerUp = "Poderes"

    var label: String { rawValue }
}

struct ShopItem: Identifiable, Hashable {
    let id: String
    let name: String
    let description: String
    let price: Int
    let category: ShopCategory
    let accentHex: UInt64
    let badgeText: String
    let isLootOnly: Bool

    init(
        id: String,
        name: String,
        description: String,
        price: Int,
        category: ShopCategory,
        accentHex: UInt64,
        badgeText: String,
        isLootOnly: Bool = false
    ) {
        self.id = id
        self.name = name
        self.description = description
        self.price = price
        self.category = category
        self.accentHex = accentHex
        self.badgeText = badgeText
        self.isLootOnly = isLootOnly
    }
}

struct UserShopState: Hashable {
    var availablePoints: Int = 30
    var ownedItemIds: Set<String> = []
    var equippedFrameId: String? = nil
    var equippedTitleId: String? = nil
    var equippedFlairId: String? = nil
}

enum ShopCatalog {
    static let items: [ShopItem] = [
        ShopItem(
            id: "frame_gold",
            name: "Moldura Ouro",
            description: "Brilho dourado de campeão ao redor do seu avatar.",
            price: 20,
            category: .avatarFrame,
            accentHex: 0xFFFFD600,
            badgeText: "OURO"
        ),
        ShopItem(
            id: "frame_champions",
            name: "Moldura Champions",
            description: "Aro azul estelar inspirado nas noites europeias.",
            price: 35,
            category: .avatarFrame,
            accentHex: 0xFF38BDF8,
            badgeText: "UCL"
        ),
        ShopItem(
            id: "frame_fire",
            name: "Moldura Fogo",
            description: "Borda flamejante para quem está em sequência quente.",
            price: 50,
            category: .avatarFrame,
            accentHex: 0xFFFF5722,
            badgeText: "FOGO"
        ),
        ShopItem(
            id: "frame_legend",
            name: "Moldura Lenda",
            description: "Aro roxo lendário reservado aos mitos do bolão.",
            price: 80,
            category: .avatarFrame,
            accentHex: 0xFFA855F7,
            badgeText: "LENDA"
        ),
        ShopItem(
            id: "title_profeta",
            name: "Profeta",
            description: "Título exibido ao lado do seu nome no chat.",
            price: 15,
            category: .titleBadge,
            accentHex: 0xFF10B981,
            badgeText: "Profeta"
        ),
        ShopItem(
            id: "title_artilheiro",
            name: "Artilheiro",
            description: "Para quem acerta placares em sequência.",
            price: 30,
            category: .titleBadge,
            accentHex: 0xFFEF4444,
            badgeText: "Artilheiro"
        ),
        ShopItem(
            id: "title_capitao",
            name: "Capitão do Grupo",
            description: "Liderança reconhecida na resenha da sala.",
            price: 45,
            category: .titleBadge,
            accentHex: 0xFF3B82F6,
            badgeText: "Capitão"
        ),
        ShopItem(
            id: "title_rei_cravada",
            name: "Rei da Cravada",
            description: "O terror dos palpites exatos de 10 pontos.",
            price: 70,
            category: .titleBadge,
            accentHex: 0xFFF59E0B,
            badgeText: "Rei da Cravada"
        ),
        ShopItem(
            id: "flair_golaco",
            name: "Destaque Golaço",
            description: "Seu balão no chat ganha destaque esmeralda.",
            price: 25,
            category: .chatFlair,
            accentHex: 0xFF00E676,
            badgeText: "GOLAÇO"
        ),
        ShopItem(
            id: "flair_vip",
            name: "Camarote VIP",
            description: "Balão VIP dourado exclusivo no bate-papo.",
            price: 60,
            category: .chatFlair,
            accentHex: 0xFFFFD600,
            badgeText: "VIP"
        ),
        ShopItem(
            id: "powerup_ice_shield",
            name: "Escudo de Gelo",
            description: "Congela e protege seu streak 🔥 se você perder 1 dia de jogos.",
            price: 30,
            category: .powerUp,
            accentHex: 0xFF38BDF8,
            badgeText: "🧊 ESCUDO"
        ),
        ShopItem(
            id: "frame_mythic_obsidian",
            name: "Moldura Obsidiana Mítica",
            description: "Exclusiva da Caixa Misteriosa: brilho mítico esmeralda-obsidiana.",
            price: 0,
            category: .avatarFrame,
            accentHex: 0xFF10B981,
            badgeText: "MÍTICA",
            isLootOnly: true
        ),
        ShopItem(
            id: "title_oraculo_supremo",
            name: "Oráculo Supremo",
            description: "Título lendário exclusivo da Caixa Misteriosa.",
            price: 0,
            category: .titleBadge,
            accentHex: 0xFFA855F7,
            badgeText: "Oráculo Supremo",
            isLootOnly: true
        )
    ]

    static func findById(_ id: String?) -> ShopItem? {
        guard let id = id, !id.isEmpty else { return nil }
        return items.first { $0.id == id }
    }
}

// MARK: - Streak, Golden Match, Live Thermometer, Reactions & Mystery Loot

struct StreakState: Codable, Hashable {
    var currentStreak: Int = 0
    var bestStreak: Int = 0
    var iceShields: Int = 0
    var lastPlayedDay: String? = nil
    var frozenDays: Int = 0
}

/// Sequência 🔥, a mesma regra do Android (updateStreakOnPrediction em Models.kt): sobe 1 por dia em que a pessoa
/// palpita e quebra se, entre o último dia palpitado e hoje, teve dia com jogo sem palpite em nenhum jogo dele. Cada
/// Escudo de Gelo segura um desses dias; faltando escudo, volta a 1 e os escudos ficam. Casos em testdata/sequencia.tsv.
/// `matchDays`: dia "yyyyMMdd" -> ids dos jogos daquele dia.
func updateStreakOnPrediction(
    state: StreakState,
    todayKey: String,
    matchDays: [String: [String]],
    predictedIds: Set<String>
) -> StreakState {
    if state.lastPlayedDay == todayKey {
        return state
    }
    var missed = 0
    if let last = state.lastPlayedDay {
        missed = matchDays.filter { day, ids in
            day > last && day < todayKey && !ids.contains(where: predictedIds.contains)
        }.count
    }
    var next = state
    if missed <= state.iceShields {
        next.iceShields -= missed
        next.frozenDays += missed
        next.currentStreak += 1
    } else {
        next.currentStreak = 1
    }
    next.bestStreak = max(next.bestStreak, next.currentStreak)
    next.lastPlayedDay = todayKey
    return next
}

/// Caixa Misteriosa da sequência, uma a cada 7 dias 🔥 (streakLootBoxes no Android). `mark` = múltiplos de 7 já
/// pagos; a marca acompanha a sequência quando ela zera, então chegar a 7 de novo paga outra caixa. Só chamar com a
/// sequência recém-gravada: um valor velho baixaria a marca e pagaria a mesma caixa duas vezes.
func streakLootBoxes(mark: Int, currentStreak: Int) -> (boxes: Int, mark: Int) {
    (max(0, currentStreak / 7 - mark), currentStreak / 7)
}

/// Os +5 pts de largada que a Cerimônia promete no 1º palpite da semana, no saldo da loja. A chave é a semana: o segundo
/// palpite da mesma semana não paga de novo. Devolve nil quando a semana já foi paga. Igual ao Android.
func withWeeklyStartBonus(credited: [String: Int], weekId: String) -> [String: Int]? {
    let key = "largada_\(weekId)"
    guard credited[key] == nil else { return nil }
    var updated = credited
    updated[key] = 5
    return updated
}

/// Mesma regra do Android (selectGoldenMatchId em Models.kt), para os dois apps darem o mesmo Jogo de Ouro:
/// jogos de hoje ou ao vivo, ordenados por id, e o String.hashCode do Java (Int32, estourando) da data.
/// Sem jogo hoje, não há Jogo de Ouro. Os casos ficam em testdata/jogo-de-ouro.tsv.
func selectGoldenMatchId(matches: [Match], todayKey: String) -> String? {
    let candidates = matches.filter { $0.dayOffset == 0 || $0.isLiveNow }.sorted { $0.id < $1.id }
    guard !candidates.isEmpty else { return nil }
    let hash = todayKey.utf16.reduce(Int32(0)) { $0 &* 31 &+ Int32($1) }
    return candidates[abs(Int(hash)) % candidates.count].id
}

func computeLiveGoalThermometer(match: Match, prediction: Prediction?) -> String? {
    guard match.status == .live || match.status == .halftime, let pred = prediction else {
        return nil
    }
    let pts = calculatePredictionPoints(match: match, prediction: pred)
    let basePts = pred.isJoker ? pts / 2 : pts
    if basePts == 10 {
        return "🎯 CRAVANDO +\(pts) AGORA!"
    }
    let homeDiff = pred.homeScore - match.homeScore
    let awayDiff = pred.awayScore - match.awayScore
    if homeDiff == 1 && awayDiff == 0 {
        return "⚡ Falta 1 gol do \(match.homeTeam.shortName) para cravar!"
    }
    if awayDiff == 1 && homeDiff == 0 {
        return "⚡ Falta 1 gol do \(match.awayTeam.shortName) para cravar!"
    }
    if pts > 0 {
        return "✅ Pontuando (+\(pts) pts)"
    }
    return nil
}

struct LiveReactionEvent: Identifiable, Hashable {
    let id: Int64
    let emoji: String
    let senderName: String
}

struct LootBoxReward: Identifiable, Hashable {
    var id: String { "\(title)_\(bonusPoints)_\(unlockedItem?.id ?? "pts")" }
    let title: String
    let description: String
    let bonusPoints: Int
    let unlockedItem: ShopItem?
}

// MARK: - GitHub Releases Auto-Update Model

struct AppUpdateInfo: Identifiable, Equatable {
    var id: String { latestVersion }
    let latestVersion: String
    let releaseNotes: String
    let ipaDownloadUrl: String
    let altStoreSourceUrl: String
    let releasePageUrl: String
    let fileSizeLabel: String
}

func isNewerVersion(_ latest: String, than current: String) -> Bool {
    func parseParts(_ v: String) -> [Int] {
        var trimmed = v.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasPrefix("v") || trimmed.hasPrefix("V") {
            trimmed = String(trimmed.dropFirst())
        }
        let mainPart = trimmed.split(separator: "-", maxSplits: 1).first.map(String.init) ?? trimmed
        return mainPart.split(separator: ".").map { part in
            let digits = part.filter { $0.isNumber }
            return Int(digits) ?? 0
        }
    }

    let latestParts = parseParts(latest)
    let currentParts = parseParts(current)
    let maxLen = max(latestParts.count, currentParts.count)
    for i in 0..<maxLen {
        let l = i < latestParts.count ? latestParts[i] : 0
        let c = i < currentParts.count ? currentParts[i] : 0
        if l != c { return l > c }
    }
    return false
}

// MARK: - Cofre da Rodada (Vault Reveal)

struct VaultMatchResult: Identifiable, Equatable {
    var id: String { matchId }
    let matchId: String
    let homeShort: String
    let awayShort: String
    let homeScore: Int
    let awayScore: Int
    let predictedHome: Int
    let predictedAway: Int
    let isJoker: Bool
    let points: Int
}

func buildPendingVaultResults(
    matches: [Match],
    predictions: [String: Prediction],
    alreadyClaimed: [String: Int]
) -> [VaultMatchResult] {
    var seen = Set<String>()
    var pending: [VaultMatchResult] = []
    for match in matches {
        guard seen.insert(match.id).inserted else { continue }
        guard match.status == .finished, let pred = predictions[match.id] else { continue }
        let pts = creditablePredictionPoints(match: match, prediction: pred)
        if let prev = alreadyClaimed[match.id], pts <= prev { continue }
        pending.append(
            VaultMatchResult(
                matchId: match.id,
                homeShort: match.homeTeam.shortName,
                awayShort: match.awayTeam.shortName,
                homeScore: match.homeScore,
                awayScore: match.awayScore,
                predictedHome: pred.homeScore,
                predictedAway: pred.awayScore,
                isJoker: pred.isJoker,
                points: pts
            )
        )
    }
    return pending.reduce(0) { $0 + $1.points } > 0 ? pending : []
}
