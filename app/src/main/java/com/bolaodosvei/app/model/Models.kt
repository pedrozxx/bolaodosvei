package com.bolaodosvei.app.model

enum class League(
    val id: String,
    val displayName: String,
    val shortName: String,
    val country: String,
    val espnSlug: String,
    val badgeTag: String,
    val accentColorHex: Long
) {
    BRASILEIRAO(
        id = "brasileirao",
        displayName = "Brasileirão Série A",
        shortName = "Brasileirão",
        country = "Brasil",
        espnSlug = "bra.1",
        badgeTag = "BRA",
        accentColorHex = 0xFF00E676
    ),
    PREMIER_LEAGUE(
        id = "premier_league",
        displayName = "Premier League",
        shortName = "Premier",
        country = "Inglaterra",
        espnSlug = "eng.1",
        badgeTag = "ING",
        accentColorHex = 0xFFA78BFA
    ),
    LA_LIGA(
        id = "la_liga",
        displayName = "La Liga",
        shortName = "La Liga",
        country = "Espanha",
        espnSlug = "esp.1",
        badgeTag = "ESP",
        accentColorHex = 0xFFFF6B6B
    ),
    CHAMPIONS_LEAGUE(
        id = "champions_league",
        displayName = "UEFA Champions League",
        shortName = "Champions",
        country = "Europa",
        espnSlug = "uefa.champions",
        badgeTag = "UCL",
        accentColorHex = 0xFF38BDF8
    ),
    LIBERTADORES(
        id = "libertadores",
        displayName = "Copa Libertadores",
        shortName = "Libertadores",
        country = "América do Sul",
        espnSlug = "conmebol.libertadores",
        badgeTag = "LIB",
        accentColorHex = 0xFFF59E0B
    ),
    COPA_DO_BRASIL(
        id = "copa_do_brasil",
        displayName = "Copa do Brasil",
        shortName = "Copa BR",
        country = "Brasil",
        espnSlug = "bra.copa_do_brazil",
        badgeTag = "CDB",
        accentColorHex = 0xFF22C55E
    ),
    SUL_AMERICANA(
        id = "sul_americana",
        displayName = "Copa Sul-Americana",
        shortName = "Sul-Americana",
        country = "América do Sul",
        espnSlug = "conmebol.sudamericana",
        badgeTag = "SUL",
        accentColorHex = 0xFF06B6D4
    );

    /**
     * Pontos corridos: uma tabela só, que vale a temporada inteira. Copa tem grupos e mata-mata,
     * e a ESPN devolve a fase de grupos até na final: posição de lá no card do palpite engana.
     */
    val isRoundRobin: Boolean get() = this == BRASILEIRAO || this == PREMIER_LEAGUE || this == LA_LIGA
}

enum class MatchStatus {
    SCHEDULED,
    LIVE,
    HALFTIME,
    FINISHED
}

enum class MatchDayFilter(val label: String) {
    PAST("Anteriores"),
    TODAY("Hoje"),
    TOMORROW("Amanhã"),
    UPCOMING("Próximos")
}

data class TeamInfo(
    val name: String,
    val shortName: String,
    val colorHex: Long,
    val logoUrl: String = ""
)

data class Match(
    val id: String,
    val league: League,
    val homeTeam: TeamInfo,
    val awayTeam: TeamInfo,
    val homeScore: Int,
    val awayScore: Int,
    val status: MatchStatus,
    val minute: Int,
    val kickoffTime: String,
    val stadium: String,
    val lastScorer: String? = null,
    val isLiveApi: Boolean = false,
    val dayOffset: Int = 0,
    val dateLabel: String = "Hoje",
    /** Horário marcado do jogo (epoch ms) vindo da ESPN; 0 = desconhecido. */
    val kickoffEpochMillis: Long = 0L,
    /** Adiado ou cancelado: a ESPN manda "post" sem completed=true (e a hora antiga continua no jogo). */
    val postponed: Boolean = false
)

data class StandingRow(
    val position: Int,
    val teamName: String,
    val shortName: String,
    val colorHex: Long,
    val logoUrl: String = "",
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int
) {
    val goalDifference: Int get() = goalsFor - goalsAgainst
}

/** Linha de um time do jogo na classificação, pelo nome (placar e tabela usam o mesmo shortDisplayName da ESPN).
 *  Sem casar pela sigla: em copa com grupos, a sigla de outro clube mostraria a posição errada. */
fun List<StandingRow>.rowFor(team: TeamInfo): StandingRow? =
    firstOrNull { it.teamName.equals(team.name, ignoreCase = true) }

data class Prediction(
    val matchId: String,
    val homeScore: Int,
    val awayScore: Int,
    val isJoker: Boolean = false
)

/**
 * Palpite fecha no apito inicial: pelo status OU pela hora marcada. Sem a hora, um status velho em
 * memória (app que ainda não atualizou) deixava palpitar com o jogo rolando. Igual em Models.swift.
 */
fun isPredictionLocked(match: Match, nowMillis: Long = System.currentTimeMillis()): Boolean =
    match.status != MatchStatus.SCHEDULED || (match.kickoffEpochMillis > 0 && nowMillis >= match.kickoffEpochMillis)

/**
 * Coringa é um por dia. Se o do dia já está num jogo que começou (pelo status OU pela hora, como o palpite),
 * ele não muda de lugar: aquele jogo pode já ter pago o 2x na loja (o crédito não volta atrás), e trocar o
 * Coringa de lugar vendo o jogo rolar não vale. Só o jogo adiado ([Match.postponed], dito pela ESPN) e ainda
 * agendado solta o Coringa: fica com a hora antiga e não paga nada. Adiado tratado como encerrado (sem a correção
 * do jogo adiado) já pagou o 2x, então segura.
 * Devolve o jogo que segura o Coringa, ou null se ele pode ir para [targetId]. Igual em Models.swift.
 */
fun lockedJokerOfDay(
    targetId: String,
    sameDay: List<Match>,
    predictions: Map<String, Prediction>,
    nowMillis: Long = System.currentTimeMillis()
): Match? = sameDay.firstOrNull {
    val postponedAndUnpaid = it.postponed && it.status == MatchStatus.SCHEDULED
    it.id != targetId && predictions[it.id]?.isJoker == true && !postponedAndUnpaid && isPredictionLocked(it, nowMillis)
}

/** Adiado ou cancelado no formato da ESPN: "post" sem completed=true ([completed] null = campo ausente). */
fun espnPostponed(state: String, completed: Boolean?): Boolean = state == "post" && completed != true

data class UserAccount(
    val id: String,
    val name: String,
    val email: String,
    val password: String,
    val avatarColorHex: Long = 0xFF00C853,
    val favoriteLeague: League = League.BRASILEIRAO,
    val avatarImagePath: String? = null
)

/**
 * Fator de redução (potência de 2) para decodificar a foto do perfil já pequena: o maior lado continua
 * com pelo menos [maxDim] px. Uma foto de 48 MP decodificada inteira ocupa ~190 MB.
 */
fun avatarSampleSize(width: Int, height: Int, maxDim: Int): Int {
    val maxSide = maxOf(width, height)
    var sample = 1
    while (maxSide / (sample * 2) >= maxDim) sample *= 2
    return sample
}

data class FriendBolao(
    val id: String,
    val name: String,
    val subtitle: String,
    val avatarColorHex: Long,
    val predictions: Map<String, Prediction>,
    val isCurrentUser: Boolean = false,
    val avatarImagePath: String? = null,
    val equippedFrameId: String? = null,
    val equippedTitle: String? = null
)

data class RoomState(
    val roomCode: String = ""
) {
    val isInRoom: Boolean
        get() = roomCode.trim().isNotEmpty()
}

data class GoalEvent(
    val id: Long,
    val match: Match,
    val scoringTeamName: String,
    val isHomeTeam: Boolean,
    val scorerName: String,
    val minute: Int
)

/** Em segundo plano, a lista de jogos nunca fica mais velha que isto (é só ela que revela os jogos do dia novo). */
const val BACKGROUND_MAX_DATA_AGE_MS = 30 * 60 * 1000L

/**
 * Em segundo plano o app consulta a ESPN quando ainda há notificação de "jogo começou" ou de gol para dar
 * hoje (jogo ao vivo ou por começar hoje, numa liga com notificação ligada) OU quando a última busca que
 * deu certo tem mais de 30 min. Sem a segunda regra, o laço parava depois do último jogo do dia (ou de
 * abrir sem rede) e não voltava: no dia seguinte não saía notificação nenhuma.
 */
fun shouldPollInBackground(
    matches: List<Match>,
    settings: NotificationSettings,
    lastSuccessMillis: Long,
    nowMillis: Long
): Boolean {
    if (League.entries.none { settings.isEnabled(it) }) return false // nenhuma liga ligada: nada a notificar
    if (nowMillis - lastSuccessMillis > BACKGROUND_MAX_DATA_AGE_MS) return true
    return matches.any { m ->
        settings.isEnabled(m.league) && (
            m.status == MatchStatus.LIVE || m.status == MatchStatus.HALFTIME ||
                (m.status == MatchStatus.SCHEDULED && m.dayOffset == 0)
            )
    }
}

data class NotificationSettings(
    val enabledLeagues: Map<League, Boolean> = League.entries.associateWith { true }
) {
    fun isEnabled(league: League): Boolean = enabledLeagues[league] ?: true
}

enum class ShopCategory(val label: String) {
    AVATAR_FRAME("Molduras"),
    TITLE_BADGE("Títulos"),
    CHAT_FLAIR("Chat VIP")
}

data class ShopItem(
    val id: String,
    val name: String,
    val description: String,
    val price: Int,
    val category: ShopCategory,
    val accentHex: Long,
    val badgeText: String
)

data class UserShopState(
    val availablePoints: Int = 0,
    val ownedItemIds: Set<String> = emptySet(),
    val equippedFrameId: String? = null,
    val equippedTitleId: String? = null,
    val equippedFlairId: String? = null
)

object ShopCatalog {
    val items: List<ShopItem> = listOf(
        ShopItem(
            id = "frame_gold",
            name = "Moldura Ouro",
            description = "Brilho dourado de campeão ao redor do seu avatar.",
            price = 20,
            category = ShopCategory.AVATAR_FRAME,
            accentHex = 0xFFFFD600L,
            badgeText = "OURO"
        ),
        ShopItem(
            id = "frame_champions",
            name = "Moldura Champions",
            description = "Aro azul estelar inspirado nas noites europeias.",
            price = 35,
            category = ShopCategory.AVATAR_FRAME,
            accentHex = 0xFF38BDF8L,
            badgeText = "UCL"
        ),
        ShopItem(
            id = "frame_fire",
            name = "Moldura Fogo",
            description = "Borda flamejante para quem está em sequência quente.",
            price = 50,
            category = ShopCategory.AVATAR_FRAME,
            accentHex = 0xFFFF5722L,
            badgeText = "FOGO"
        ),
        ShopItem(
            id = "frame_legend",
            name = "Moldura Lenda",
            description = "Aro roxo lendário reservado aos mitos do bolão.",
            price = 80,
            category = ShopCategory.AVATAR_FRAME,
            accentHex = 0xFFA855F7L,
            badgeText = "LENDA"
        ),
        ShopItem(
            id = "title_profeta",
            name = "Profeta",
            description = "Título exibido ao lado do seu nome no chat.",
            price = 15,
            category = ShopCategory.TITLE_BADGE,
            accentHex = 0xFF10B981L,
            badgeText = "Profeta"
        ),
        ShopItem(
            id = "title_artilheiro",
            name = "Artilheiro",
            description = "Para quem acerta placares em sequência.",
            price = 30,
            category = ShopCategory.TITLE_BADGE,
            accentHex = 0xFFEF4444L,
            badgeText = "Artilheiro"
        ),
        ShopItem(
            id = "title_capitao",
            name = "Capitão do Grupo",
            description = "Liderança reconhecida na resenha da sala.",
            price = 45,
            category = ShopCategory.TITLE_BADGE,
            accentHex = 0xFF3B82F6L,
            badgeText = "Capitão"
        ),
        ShopItem(
            id = "title_rei_cravada",
            name = "Rei da Cravada",
            description = "O terror dos palpites exatos de 10 pontos.",
            price = 70,
            category = ShopCategory.TITLE_BADGE,
            accentHex = 0xFFF59E0BL,
            badgeText = "Rei da Cravada"
        ),
        ShopItem(
            id = "flair_golaco",
            name = "Destaque Golaço",
            description = "Seu balão no chat ganha destaque esmeralda.",
            price = 25,
            category = ShopCategory.CHAT_FLAIR,
            accentHex = 0xFF00E676L,
            badgeText = "GOLAÇO"
        ),
        ShopItem(
            id = "flair_vip",
            name = "Camarote VIP",
            description = "Balão VIP dourado exclusivo no bate-papo.",
            price = 60,
            category = ShopCategory.CHAT_FLAIR,
            accentHex = 0xFFFFD600L,
            badgeText = "VIP"
        )
    )

    fun findById(id: String?): ShopItem? =
        if (id.isNullOrBlank()) null else items.firstOrNull { it.id == id }
}

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderAvatarColorHex: Long,
    val senderTitle: String? = null,
    val senderFlair: String? = null,
    val text: String,
    val timestampMillis: Long,
    val isCurrentUser: Boolean = false
)

/** Últimas 100 mensagens em ordem, sem id repetido (a lista do chat usa o id como chave e quebra com duplicata). */
// Descarta o id repetido ANTES de ordenar: fica a primeira cópia na ordem em que o servidor guardou
// (quem chama entrega nessa ordem). O horário vem do cliente e pode ser forjado para passar na frente.
fun List<ChatMessage>.recentUniqueChat(): List<ChatMessage> =
    distinctBy { it.id }.sortedBy { it.timestampMillis }.takeLast(100)

/**
 * Conversa = lista do servidor + as minhas que ainda não apareceram nela (outbox); a cópia do servidor vence
 * pelo id. Devolve também os ids do outbox que o servidor já mostra: só esses saem do outbox. O "ok" do POST
 * não serve para isso: pode chegar antes da resposta de uma busca velha (a mensagem piscaria) e um POST que
 * estourou o tempo pode ter chegado (não é mais "não enviada"). Igual em Models.swift.
 */
fun mergeChatOutbox(remote: List<ChatMessage>, outbox: Collection<ChatMessage>): Pair<List<ChatMessage>, Set<String>> {
    val remoteIds = remote.mapTo(HashSet()) { it.id }
    return (remote + outbox).recentUniqueChat() to outbox.mapNotNullTo(HashSet()) { m -> m.id.takeIf { it in remoteIds } }
}

data class DailyChallenge(
    val id: String,
    val title: String,
    val description: String,
    val rewardPoints: Int,
    val progress: Int,
    val target: Int,
    val claimed: Boolean
)

data class UserStats(
    val exactHits: Int = 0,
    val outcomeHits: Int = 0,
    val totalEvaluated: Int = 0,
    val currentStreak: Int = 0,
    val accuracyPercent: Int = 0
)

/**
 * Status do jogo a partir da ESPN. "post" sozinho não quer dizer encerrado: jogo adiado ou cancelado vem
 * como "post" com completed=false e placar 0x0, e antes virava FINISHED e pagava pontos. Igual em Models.swift.
 */
fun espnMatchStatus(state: String, detail: String, completed: Boolean): MatchStatus = when {
    state == "in" && detail.contains("HT", ignoreCase = true) -> MatchStatus.HALFTIME
    state == "in" -> MatchStatus.LIVE
    state == "post" && completed -> MatchStatus.FINISHED
    else -> MatchStatus.SCHEDULED
}
/** Filtro "Anteriores": dos encerrados (fetchPastMatches só traz esses), os que você palpitou, do mais recente para o mais antigo. */
fun pastPredictionHistory(past: List<Match>, predictions: Map<String, Prediction>): List<Match> =
    past.filter { predictions.containsKey(it.id) }
        .sortedWith(compareByDescending<Match> { it.dayOffset }.thenByDescending { it.kickoffTime })

fun calculatePredictionPoints(match: Match, prediction: Prediction?): Int {
    if (prediction == null || match.status == MatchStatus.SCHEDULED) return 0
    val base = if (prediction.homeScore == match.homeScore && prediction.awayScore == match.awayScore) {
        10
    } else {
        val actualDiff = match.homeScore - match.awayScore
        val predDiff = prediction.homeScore - prediction.awayScore
        val sameOutcome = (actualDiff > 0 && predDiff > 0) ||
            (actualDiff < 0 && predDiff < 0) ||
            (actualDiff == 0 && predDiff == 0)
        if (!sameOutcome) 0 else if (actualDiff == predDiff) 7 else 5
    }
    return if (prediction.isJoker) base * 2 else base
}

/** Pontos que já podem virar crédito permanente na loja: só com o jogo encerrado (placar parcial ainda muda). */
fun creditablePredictionPoints(match: Match, prediction: Prediction?): Int =
    if (match.status == MatchStatus.FINISHED) calculatePredictionPoints(match, prediction) else 0
