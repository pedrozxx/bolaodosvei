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

data class SavedAccountSummary(
    val id: String,
    val name: String,
    val email: String,
    val avatarColorHex: Long,
    val avatarImagePath: String? = null
)

/**
 * Maior potência de 2 que mantém o maior lado com pelo menos [maxDim] px.
 * Uma foto de 48 MP decodificada inteira ocupa ~190 MB.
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
    val equippedTitle: String? = null,
    val avatarPhotoBase64: String? = null,
    val weeklyPoints: Int = 0,
    val weekId: String = "",
    val joinedAt: Long = 0L,
    val lastActiveAt: Long = 0L,
    val isRoomOwner: Boolean = false
)

const val ROOM_OWNER_INACTIVITY_LIMIT_MS: Long = 3L * 24 * 60 * 60 * 1000L

/**
 * Resolves the active owner of a room: the oldest member (by joinedAt) who has been active
 * within [inactivityLimitMs] (default 3 days), falling back to the oldest member if all are inactive.
 */
fun resolveRoomOwnerId(
    participants: List<FriendBolao>,
    nowMillis: Long = System.currentTimeMillis(),
    inactivityLimitMs: Long = ROOM_OWNER_INACTIVITY_LIMIT_MS
): String? {
    if (participants.isEmpty()) return null
    val ordered = participants.sortedWith(
        compareBy<FriendBolao> { if (it.joinedAt > 0L) it.joinedAt else Long.MAX_VALUE }
            .thenBy { it.id }
    )
    val activeOwner = ordered.firstOrNull { member ->
        member.lastActiveAt <= 0L || (nowMillis - member.lastActiveAt) <= inactivityLimitMs
    }
    return (activeOwner ?: ordered.first()).id
}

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

/**
 * Quanto valem os dias seguintes e a tabela da ESPN. O placar de hoje é buscado a cada volta (60 s); o resto
 * quase não muda, e buscar tudo a cada volta dava 42 GETs por minuto (7 ligas × 5 dias + 7 tabelas).
 */
const val ESPN_SLOW_MAX_AGE_MS = 10 * 60 * 1000L

/**
 * A resposta guardada em [cache] serve por [maxAgeMs]. Falha (null) não fica guardada: a próxima volta tenta
 * de novo. O que venceu sai do [cache] a cada busca nova, então ele não cresce com os dias. Idade negativa
 * (relógio do aparelho voltou) conta como vencida.
 */
fun <V : Any> cachedFetch(
    cache: MutableMap<String, Pair<Long, V>>,
    key: String,
    maxAgeMs: Long,
    nowMillis: Long,
    fetch: () -> V?
): V? {
    cache[key]?.let { (at, value) -> if (nowMillis - at in 0 until maxAgeMs) return value }
    val fresh = fetch() ?: return null
    cache.values.removeAll { nowMillis - it.first !in 0 until maxAgeMs }
    cache[key] = nowMillis to fresh
    return fresh
}

/** O lastActiveAt decide o dono da sala com janela de 3 dias: renovar a cada 6 h sobra. */
const val BOLAO_KEEPALIVE_MS = 6 * 60 * 60 * 1000L

/**
 * A atualização dos placares reenvia o meu bolão para a sala quando a pontuação da semana (semana, pontos) muda
 * ou quando o último envio tem [BOLAO_KEEPALIVE_MS]. Palpite, perfil e loja já vão na hora em que mudam.
 */
fun shouldRepushBolao(
    weekPointsBefore: Pair<String, Int>,
    weekPointsAfter: Pair<String, Int>,
    lastPushMillis: Long,
    nowMillis: Long
): Boolean = weekPointsBefore != weekPointsAfter || nowMillis - lastPushMillis >= BOLAO_KEEPALIVE_MS

data class NotificationSettings(
    val enabledLeagues: Map<League, Boolean> = League.entries.associateWith { true }
) {
    fun isEnabled(league: League): Boolean = enabledLeagues[league] ?: true
}

enum class ShopCategory(val label: String) {
    AVATAR_FRAME("Molduras"),
    TITLE_BADGE("Títulos"),
    CHAT_FLAIR("Chat VIP"),
    POWER_UP("Poderes")
}

data class ShopItem(
    val id: String,
    val name: String,
    val description: String,
    val price: Int,
    val category: ShopCategory,
    val accentHex: Long,
    val badgeText: String,
    val isLootOnly: Boolean = false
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
        ),
        ShopItem(
            id = "powerup_ice_shield",
            name = "Escudo de Gelo",
            description = "Congela seu streak por 1 dia de jogos se você esquecer de palpitar.",
            price = 30,
            category = ShopCategory.POWER_UP,
            accentHex = 0xFF38BDF8L,
            badgeText = "ESCUDO"
        ),
        ShopItem(
            id = "frame_mythic_obsidian",
            name = "Moldura Obsidiana Mítica",
            description = "Exclusiva da Caixa Misteriosa: aura obsidiana com brilho esmeralda.",
            price = 0,
            category = ShopCategory.AVATAR_FRAME,
            accentHex = 0xFF10B981L,
            badgeText = "MÍTICA",
            isLootOnly = true
        ),
        ShopItem(
            id = "title_oraculo_supremo",
            name = "Oráculo Supremo",
            description = "Título exclusivo da Caixa Misteriosa para mestres da previsão.",
            price = 0,
            category = ShopCategory.TITLE_BADGE,
            accentHex = 0xFFA855F7L,
            badgeText = "Oráculo Supremo",
            isLootOnly = true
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

data class WeeklyRankingEntry(
    val userId: String,
    val name: String,
    val avatarColorHex: Long,
    val avatarPhotoBase64: String? = null,
    val equippedFrameId: String? = null,
    val points: Int,
    val exactHits: Int = 0
)

data class LastWeekResult(
    val weekId: String,
    val weekLabel: String,
    val entries: List<WeeklyRankingEntry>
)

data class MatchOracle(
    val homeWinPct: Int,
    val drawPct: Int,
    val awayWinPct: Int,
    val favorite: String
)

fun computeMatchOracle(match: Match, standings: List<StandingRow>): MatchOracle {
    if (standings.isEmpty()) {
        return MatchOracle(homeWinPct = 42, drawPct = 28, awayWinPct = 30, favorite = "home")
    }
    fun findRow(team: TeamInfo): StandingRow? = standings.firstOrNull { row ->
        row.teamName.equals(team.name, ignoreCase = true) ||
            row.shortName.equals(team.shortName, ignoreCase = true) ||
            row.teamName.contains(team.name, ignoreCase = true) ||
            team.name.contains(row.teamName, ignoreCase = true)
    }

    val homeRow = findRow(match.homeTeam)
    val awayRow = findRow(match.awayTeam)
    if (homeRow == null && awayRow == null) {
        return MatchOracle(homeWinPct = 42, drawPct = 28, awayWinPct = 30, favorite = "home")
    }

    val totalTeams = standings.size.coerceAtLeast(10)
    fun rating(row: StandingRow?): Double {
        if (row == null) return 0.5
        val rankScore = (totalTeams - row.position + 1).toDouble() / totalTeams.toDouble()
        val gdScore = (row.goalDifference.coerceIn(-25, 25) + 25).toDouble() / 50.0
        val ppgScore = if (row.played > 0) (row.points.toDouble() / (row.played * 3.0)).coerceIn(0.0, 1.0) else 0.5
        return (rankScore * 0.45) + (ppgScore * 0.40) + (gdScore * 0.15)
    }

    // Small home-field advantage (+0.08)
    val homeStrength = rating(homeRow) + 0.08
    val awayStrength = rating(awayRow)
    val diff = (homeStrength - awayStrength).coerceIn(-0.85, 0.85)

    val drawPct = (30.0 - kotlin.math.abs(diff) * 18.0).toInt().coerceIn(16, 34)
    val remaining = 100 - drawPct
    val homeShare = (0.5 + diff * 0.48).coerceIn(0.18, 0.82)
    val homePct = (remaining * homeShare).toInt().coerceIn(12, remaining - 12)
    val awayPct = (remaining - homePct).coerceAtLeast(1)

    val favorite = when {
        homePct >= awayPct && homePct >= drawPct -> "home"
        awayPct > homePct && awayPct >= drawPct -> "away"
        else -> "draw"
    }
    return MatchOracle(
        homeWinPct = homePct,
        drawPct = drawPct,
        awayWinPct = awayPct,
        favorite = favorite
    )
}

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val fileSizeMb: String = "~22 MB"
)

fun isNewerVersion(latest: String, current: String): Boolean {
    fun parseParts(v: String): List<Int> =
        v.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .split(".")
            .map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }

    val latestParts = parseParts(latest)
    val currentParts = parseParts(current)
    val maxLen = maxOf(latestParts.size, currentParts.size)
    for (i in 0 until maxLen) {
        val l = latestParts.getOrElse(i) { 0 }
        val c = currentParts.getOrElse(i) { 0 }
        if (l != c) return l > c
    }
    return false
}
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

data class StreakState(
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val iceShields: Int = 0,
    val lastPlayedDay: String? = null,
    val frozenDays: Int = 0
)

fun updateStreakOnPrediction(
    state: StreakState,
    todayKey: String,
    lastMatchDayBeforeToday: String?
): StreakState {
    if (state.lastPlayedDay == todayKey) return state
    val continued = state.lastPlayedDay == null ||
        lastMatchDayBeforeToday == null ||
        state.lastPlayedDay == lastMatchDayBeforeToday
    return if (continued) {
        val next = state.currentStreak + 1
        state.copy(
            currentStreak = next,
            bestStreak = maxOf(state.bestStreak, next),
            lastPlayedDay = todayKey
        )
    } else if (state.iceShields > 0) {
        val next = state.currentStreak + 1
        state.copy(
            currentStreak = next,
            bestStreak = maxOf(state.bestStreak, next),
            iceShields = state.iceShields - 1,
            lastPlayedDay = todayKey,
            frozenDays = state.frozenDays + 1
        )
    } else {
        state.copy(
            currentStreak = 1,
            bestStreak = maxOf(state.bestStreak, 1),
            lastPlayedDay = todayKey
        )
    }
}

fun selectGoldenMatchId(matches: List<Match>, todayKey: String): String? {
    val candidates = matches
        .filter { it.dayOffset == 0 || it.status == MatchStatus.LIVE || it.status == MatchStatus.HALFTIME }
        .sortedBy { it.id }
    if (candidates.isEmpty()) return null
    val idx = kotlin.math.abs(todayKey.hashCode()) % candidates.size
    return candidates[idx].id
}

fun computeLiveGoalThermometer(match: Match, prediction: Prediction?): String? {
    if (prediction == null) return null
    if (match.status != MatchStatus.LIVE && match.status != MatchStatus.HALFTIME) return null
    val pts = calculatePredictionPoints(match, prediction)
    if (prediction.homeScore == match.homeScore && prediction.awayScore == match.awayScore) {
        return "🎯 CRAVANDO +$pts AGORA!"
    }
    if (prediction.homeScore == match.homeScore + 1 && prediction.awayScore == match.awayScore) {
        return "⚡ Falta 1 gol do ${match.homeTeam.shortName} para cravar!"
    }
    if (prediction.awayScore == match.awayScore + 1 && prediction.homeScore == match.homeScore) {
        return "⚡ Falta 1 gol do ${match.awayTeam.shortName} para cravar!"
    }
    return if (pts > 0) "✅ Pontuando (+$pts pts)" else null
}

data class LiveReactionEvent(
    val id: Long,
    val emoji: String,
    val senderName: String
)

data class LootBoxReward(
    val title: String,
    val description: String,
    val bonusPoints: Int,
    val unlockedItem: ShopItem? = null
)

data class VaultMatchResult(
    val matchId: String,
    val homeShort: String,
    val awayShort: String,
    val homeScore: Int,
    val awayScore: Int,
    val predictedHome: Int,
    val predictedAway: Int,
    val isJoker: Boolean,
    val points: Int
)

fun buildPendingVaultResults(
    matches: List<Match>,
    predictions: Map<String, Prediction>,
    alreadyClaimed: Map<String, Int>
): List<VaultMatchResult> {
    val pending = matches
        .distinctBy { it.id }
        .mapNotNull { match ->
            if (match.status != MatchStatus.FINISHED) return@mapNotNull null
            val pred = predictions[match.id] ?: return@mapNotNull null
            val pts = creditablePredictionPoints(match, pred)
            val prev = alreadyClaimed[match.id]
            if (prev != null && pts <= prev) return@mapNotNull null
            VaultMatchResult(
                matchId = match.id,
                homeShort = match.homeTeam.shortName,
                awayShort = match.awayTeam.shortName,
                homeScore = match.homeScore,
                awayScore = match.awayScore,
                predictedHome = pred.homeScore,
                predictedAway = pred.awayScore,
                isJoker = pred.isJoker,
                points = pts
            )
        }
    return if (pending.sumOf { it.points } > 0) pending else emptyList()
}

private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$")

private val BOGUS_EMAIL_DOMAINS = setOf(
    "teste.com", "test.com", "example.com", "fake.com", "email.com", "mail.com",
    "a.com", "aa.aa", "teste.teste", "abc.abc", "teste.com.br", "test.com.br", "fake.com.br"
)

private val KNOWN_EMAIL_PROVIDERS = setOf(
    "gmail.com", "googlemail.com", "hotmail.com", "outlook.com", "live.com", "msn.com",
    "yahoo.com", "yahoo.com.br", "icloud.com", "me.com", "uol.com.br", "bol.com.br",
    "terra.com.br", "ig.com.br", "globo.com", "globomail.com", "proton.me",
    "protonmail.com", "zoho.com", "aol.com"
)

private val ALLOWED_EMAIL_SUFFIXES = listOf(
    ".com.br", ".org.br", ".net.br", ".edu.br", ".gov.br",
    ".com", ".org", ".net", ".edu", ".gov", ".io", ".dev", ".me", ".br", ".app", ".co"
)

/** Validates that an email has a strict real-world format and plausible domain/TLD. */
fun isValidEmail(email: String): Boolean {
    val clean = email.trim()
    if (clean.isEmpty() || clean.length > 254 || clean.any { it.isWhitespace() }) return false
    if (clean.contains("..")) return false
    if (!EMAIL_REGEX.matches(clean)) return false

    val atIndex = clean.indexOf('@')
    if (atIndex <= 0) return false
    val local = clean.substring(0, atIndex)
    val domain = clean.substring(atIndex + 1).lowercase()

    if (local.length !in 2..64 || local.startsWith('.') || local.endsWith('.')) return false
    if (domain.startsWith('.') || domain.endsWith('.')) return false
    if (domain in BOGUS_EMAIL_DOMAINS) return false

    val tld = domain.substringAfterLast('.', "")
    if (tld.length < 2 || !tld.all { it.isLetter() }) return false

    val labels = domain.split('.')
    if (labels.any { it.isEmpty() }) return false
    if (labels.first().length < 2) return false

    if (domain in KNOWN_EMAIL_PROVIDERS) return true
    return ALLOWED_EMAIL_SUFFIXES.any { suffix ->
        domain.endsWith(suffix) && domain.length > suffix.length + 1
    }
}
