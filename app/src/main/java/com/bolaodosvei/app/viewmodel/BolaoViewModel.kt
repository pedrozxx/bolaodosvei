package com.bolaodosvei.app.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bolaodosvei.app.BuildConfig
import com.bolaodosvei.app.data.AppRepository
import com.bolaodosvei.app.data.AppUpdater
import com.bolaodosvei.app.model.*
import com.bolaodosvei.app.notifications.MatchNotificationManager
import com.bolaodosvei.app.notifications.MatchSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class BolaoUiState(
    val currentUser: UserAccount? = null,
    /** Jogos encerrados dos últimos 7 dias (filtro "Anteriores"); null = ainda não carregou. */
    val pastMatches: List<Match>? = null,
    val isLoadingPastMatches: Boolean = false,
    /** A última busca na ESPN não teve resposta nenhuma: a lista na tela é a anterior (ou vazia). */
    val espnOffline: Boolean = false,
    val matches: List<Match> = emptyList(),
    val standings: Map<League, List<StandingRow>> = emptyMap(),
    /** Ligas cuja classificação veio da ESPN nesta sessão; as outras ainda mostram a tabela de exemplo. */
    val liveStandingLeagues: Set<League> = emptySet(),
    val userPredictions: Map<String, Prediction> = emptyMap(),
    val participants: List<FriendBolao> = emptyList(),
    val roomState: RoomState = RoomState(),
    val roomSyncStatus: String = "Entre ou crie uma sala usando um Código da Sala.",
    val isServerConnected: Boolean = false,
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val selectedLeague: League = League.BRASILEIRAO,
    val activeGoalEvent: GoalEvent? = null,
    val inAppBanner: String? = null,
    val isRefreshing: Boolean = false,
    val lastUpdated: String = "Agora",
    val selectedThemeId: String = "default_black",
    val shopState: UserShopState = UserShopState(),
    val chatMessages: List<ChatMessage> = emptyList(),
    /** Mensagens minhas que não chegaram à sala: o chat mostra "não enviada · toque para reenviar". */
    val chatFailedIds: Set<String> = emptySet(),
    val upcomingMatches: List<Match> = emptyList(),
    val dailyChallenges: List<DailyChallenge> = emptyList(),
    val userStats: UserStats = UserStats(),
    val currentWeekLabel: String = "",
    val userWeeklyPoints: Int = 0,
    val lastWeekResult: LastWeekResult? = null,
    val availableUpdate: AppUpdateInfo? = null,
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadProgress: Float = 0f,
    val updateError: String? = null,
    val roomPin: String = "",
    val savedAccounts: List<SavedAccountSummary> = emptyList(),
    val pendingVaultResults: List<VaultMatchResult> = emptyList(),
    val isVaultOpen: Boolean = false,
    val streakState: StreakState = StreakState(),
    val goldenMatchId: String? = null,
    val rankDeltas: Map<String, Int> = emptyMap(),
    val liveReactions: List<LiveReactionEvent> = emptyList(),
    val pendingLootBoxes: Int = 0,
    val lastLootReward: LootBoxReward? = null,
    val showWeeklyCeremony: Boolean = false
) {
    val userTotalPoints: Int
        get() = userWeeklyPoints

    val currentUserRank: Int
        get() {
            if (participants.isEmpty()) return 1
            val sorted = participants.sortedByDescending { person ->
                if (person.weeklyPoints > 0) person.weeklyPoints
                else matches.sumOf { m -> calculatePredictionPoints(m, person.predictions[m.id]) }
            }
            val idx = sorted.indexOfFirst { it.isCurrentUser }
            return if (idx >= 0) idx + 1 else 1
        }
}

class BolaoViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppRepository(application)
    private val notificationManager = MatchNotificationManager(application)

    private val _uiState = MutableStateFlow(BolaoUiState())
    val uiState: StateFlow<BolaoUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var syncJob: Job? = null
    /** Com o app em segundo plano o laço não sincroniza a sala nem o chat (ver onAppVisibilityChanged). */
    private var appInForeground = true
    /** Hora da última busca na ESPN que deu certo: em segundo plano, dado velho também dispara busca. */
    private var lastEspnSuccessMillis = 0L
    private var chatScreenVisible = false
    private var chatPollingJob: Job? = null
    /** Um envio do meu bolão por vez (ver pushMyBolao). */
    private val bolaoPushLock = Mutex()
    /** Mensagens minhas que ainda não chegaram à sala (enviando ou falharam): ficam na conversa até chegar. */
    private val chatOutbox = mutableMapOf<String, ChatMessage>()
    /** Buscas do chat: a resposta de uma busca mais velha que a última aplicada é descartada. */
    private var chatFetchStarted = 0
    private var chatFetchApplied = 0
    private val goalEventIdCounter = AtomicLong(System.currentTimeMillis())
    private val reactionIdCounter = AtomicLong(System.currentTimeMillis())
    private var previousRanks: Map<String, Int> = emptyMap()

    private val scorersByLeague = mapOf(
        League.BRASILEIRAO to listOf("Pedro", "Estêvão", "Luiz Henrique", "Lucas Moura", "Yuri Alberto", "Hulk"),
        League.PREMIER_LEAGUE to listOf("Saka", "Salah", "Haaland", "Cole Palmer", "Bruno Guimarães", "Ødegaard"),
        League.LA_LIGA to listOf("Vini Jr", "Mbappé", "Lamine Yamal", "Raphinha", "Griezmann", "Bellingham"),
        League.CHAMPIONS_LEAGUE to listOf("Mbappé", "Vini Jr", "Haaland", "Salah", "Kane", "Lamine Yamal"),
        League.LIBERTADORES to listOf("Luiz Henrique", "Pedro", "Estêvão", "Hulk", "Calleri", "Borja"),
        League.COPA_DO_BRASIL to listOf("Pedro", "Hulk", "Yuri Alberto", "Vegetti", "Luciano", "Paulinho"),
        League.SUL_AMERICANA to listOf("Matheus Pereira", "Yuri Alberto", "Borré", "Garro", "Alan Patrick", "Kaio Jorge")
    )

    init {
        val savedUser = repository.getCurrentUser()
        val initialMatches = emptyList<Match>()
        val initialStandings = League.entries.associateWith { repository.getDefaultStandings(it) }
        val preds = savedUser?.let { repository.loadPredictions(it.id) } ?: emptyMap()
        val notifSettings = repository.loadNotificationSettings()
        val savedRoom = repository.loadRoomCode()
        val hasServer = repository.hasSyncServer()
        val initialShop = savedUser?.let { repository.creditMatchPoints(it.id, initialMatches, preds) } ?: UserShopState()
        val initialChat = repository.loadLocalChat(savedRoom, savedUser?.id)
        val initialParticipants = repository.buildLocalRealParticipants(savedUser, preds)
        val initialWeeklyPair = if (savedUser != null) {
            repository.recordWeeklyPointsAndCheckRollover(savedUser, initialMatches, preds, initialParticipants)
        } else {
            0 to repository.loadLastWeekResult()
        }
        val initialStreak = savedUser?.let { repository.loadStreakState(it.id) } ?: StreakState()
        val initialStats = computeUserStats(initialMatches, preds)
        val initialLootBoxes = savedUser?.let {
            repository.syncLootMilestones(it.id, initialStats.exactHits)
        } ?: 0
        val initialLastWeek = initialWeeklyPair.second
        val shouldShowCeremony = initialLastWeek != null && !repository.hasSeenWeeklyCeremony(initialLastWeek.weekLabel)
        previousRanks = computeRanksMap(initialParticipants, initialMatches)

        _uiState.value = BolaoUiState(
            currentUser = savedUser,
            matches = initialMatches,
            standings = initialStandings,
            userPredictions = preds,
            participants = initialParticipants,
            roomState = RoomState(savedRoom),
            isServerConnected = hasServer,
            roomSyncStatus = buildRoomStatusText(savedRoom, hasServer, null),
            notificationSettings = notifSettings,
            lastUpdated = currentTimeString(),
            selectedThemeId = repository.loadSelectedThemeId(),
            shopState = initialShop,
            chatMessages = initialChat,
            upcomingMatches = initialMatches,
            dailyChallenges = computeDailyChallenges(savedUser?.id, initialMatches, preds),
            userStats = initialStats,
            currentWeekLabel = repository.currentWeekLabel(),
            userWeeklyPoints = initialWeeklyPair.first,
            lastWeekResult = initialLastWeek,
            roomPin = repository.loadRoomPin(),
            savedAccounts = repository.getSavedAccountSummaries(),
            streakState = initialStreak,
            pendingLootBoxes = initialLootBoxes,
            showWeeklyCeremony = shouldShowCeremony
        )

        MatchSyncWorker.schedulePeriodicSync(application)
        refreshLiveData()
        startLiveEngine()
        loadPastMatches() // credita jogo que terminou depois da meia-noite
        if (savedRoom.isNotBlank() && hasServer) {
            refreshChat()
        }
        viewModelScope.launch {
            val currentVer = installedAppVersion()
            val update = repository.checkLatestRelease(currentVer)
            if (update != null && isNewerVersion(update.latestVersion, currentVer)) {
                _uiState.update { it.copy(availableUpdate = update) }
            }
        }
    }

    private fun installedAppVersion(): String =
        BuildConfig.VERSION_NAME.trim().ifBlank {
            try {
                val app = getApplication<Application>()
                app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "1.0.0"
            } catch (_: Exception) {
                "1.0.0"
            }
        }

    /** Dia (yyyyMMdd) em que os anteriores foram carregados por completo; muda à meia-noite e força nova busca. */
    private var pastMatchesDay: String? = null
    /** Última busca automática: carga incompleta (liga sem resposta, jogo ainda ao vivo) tenta de novo, mas não a cada minuto. */
    private var pastMatchesTriedAt = 0L

    private fun todayKey(): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    /**
     * Busca os encerrados dos últimos 7 dias e credita os pontos que faltavam. Chamada na abertura, a cada
     * atualização (não faz nada se já carregou hoje) e ao abrir o filtro "Anteriores" ([fromUser]: só aí a
     * falha vira aviso). Carga parcial (alguma liga sem resposta) é mostrada e tentada de novo depois.
     */
    fun loadPastMatches(fromUser: Boolean = false) {
        val day = todayKey() // antes da busca: uma busca que atravessa a meia-noite não marca o dia seguinte
        if (_uiState.value.isLoadingPastMatches || pastMatchesDay == day) return
        val now = System.currentTimeMillis()
        // Sozinho (sem ser o toque no filtro): só com alguém logado para creditar, e uma vez a cada 10 min.
        // ponytail: intervalo fixo, sem backoff; 49 consultas a cada 10 min no pior caso (ESPN instável o dia todo).
        if (!fromUser && (_uiState.value.currentUser == null || now - pastMatchesTriedAt < 10 * 60_000L)) return
        pastMatchesTriedAt = now
        _uiState.update { it.copy(isLoadingPastMatches = true) }
        viewModelScope.launch {
            try {
                val past = repository.fetchPastMatches()
                if (past == null) {
                    if (fromUser) showBanner("Sem conexão com a ESPN: não deu para carregar os jogos anteriores")
                    return@launch
                }
                val user = _uiState.value.currentUser
                // Dia marcado só com a carga completa e com alguém para creditar: quem entra na conta depois
                // da primeira carga ainda recebe os pontos hoje.
                if (past.complete && user != null) pastMatchesDay = day
                val shop = user?.let { repository.creditMatchPoints(it.id, past.matches, _uiState.value.userPredictions) }
                _uiState.update { state ->
                    state.copy(
                        pastMatches = past.matches,
                        shopState = shop ?: state.shopState,
                        pendingVaultResults = computePendingVault(user, state.matches, past.matches, state.userPredictions)
                    )
                }
            } finally {
                _uiState.update { it.copy(isLoadingPastMatches = false) }
            }
        }
    }

    private fun buildRoomStatusText(roomCode: String, hasServer: Boolean, count: Int?): String {
        if (roomCode.isBlank()) {
            return "Digite o Código da Sala dos seus amigos ou crie uma nova sala."
        }
        if (!hasServer) {
            return "Sala $roomCode ativa neste aparelho. Para sincronizar entre celulares diferentes, publique o servidor da pasta server/ e informe o endereço no APK."
        }
        return if (count != null) {
            "Sala $roomCode sincronizada às ${currentTimeString()} ($count participante${if (count == 1) "" else "s"})"
        } else {
            "Conectado à sala $roomCode"
        }
    }

    private fun currentTimeString(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    fun refreshLiveData() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                val previousMatches = _uiState.value.matches.associateBy { it.id }
                val allSchedule = repository.fetchScheduleMatches(previous = _uiState.value.upcomingMatches)
                if (allSchedule == null) {
                    // Falha não é "sem jogos": mantém os últimos placares na tela e avisa uma vez por queda.
                    if (!_uiState.value.espnOffline) {
                        showBanner(
                            if (_uiState.value.matches.isEmpty()) "Sem conexão com a ESPN: não deu para carregar os jogos"
                            else "Sem conexão com a ESPN: mostrando os últimos placares"
                        )
                    }
                    _uiState.update { it.copy(espnOffline = true) }
                    if (appInForeground) syncRoomNow()
                    return@launch
                }
                lastEspnSuccessMillis = System.currentTimeMillis()
                val fetchedMatches = allSchedule.filter {
                    it.dayOffset == 0 || it.status == MatchStatus.LIVE || it.status == MatchStatus.HALFTIME
                }
                val fetchedStandings = repository.fetchStandings()

                fetchedMatches.forEach { updated ->
                    val prev = previousMatches[updated.id]
                    if (prev != null) {
                        if (prev.status == MatchStatus.SCHEDULED && updated.status == MatchStatus.LIVE) {
                            triggerMatchStartedNotification(updated)
                        }
                        if (updated.homeScore > prev.homeScore) {
                            emitGoalEvent(updated, isHome = true, scorer = updated.lastScorer ?: "Gol do Mandante")
                        } else if (updated.awayScore > prev.awayScore) {
                            emitGoalEvent(updated, isHome = false, scorer = updated.lastScorer ?: "Gol do Visitante")
                        }
                    }
                }

                loadPastMatches()
                val goldenId = selectGoldenMatchId(fetchedMatches, todayKey())
                _uiState.update { state ->
                    val updatedShop = state.currentUser?.let { user ->
                        repository.creditMatchPoints(user.id, fetchedMatches, state.userPredictions, goldenId)
                    } ?: state.shopState
                    val weeklyPair = state.currentUser?.let { user ->
                        repository.recordWeeklyPointsAndCheckRollover(
                            user,
                            fetchedMatches,
                            state.userPredictions,
                            state.participants,
                            goldenId
                        )
                    } ?: (0 to repository.loadLastWeekResult())
                    val stats = computeUserStats(allSchedule, state.userPredictions)
                    val pendingBoxes = state.currentUser?.let { user ->
                        repository.syncLootMilestones(user.id, stats.exactHits)
                    } ?: 0
                    val deltas = updateRanksAndNotify(state.participants, fetchedMatches)
                    val lastWeek = weeklyPair.second
                    val showCeremony = state.showWeeklyCeremony ||
                        (lastWeek != null && !repository.hasSeenWeeklyCeremony(lastWeek.weekLabel))
                    state.copy(
                        matches = fetchedMatches,
                        upcomingMatches = allSchedule,
                        standings = state.standings + fetchedStandings,
                        liveStandingLeagues = state.liveStandingLeagues + fetchedStandings.keys,
                        isRefreshing = false,
                        lastUpdated = currentTimeString(),
                        espnOffline = false,
                        shopState = updatedShop,
                        dailyChallenges = computeDailyChallenges(state.currentUser?.id, fetchedMatches, state.userPredictions),
                        userStats = stats,
                        currentWeekLabel = repository.currentWeekLabel(),
                        userWeeklyPoints = weeklyPair.first,
                        lastWeekResult = lastWeek,
                        goldenMatchId = goldenId,
                        pendingLootBoxes = pendingBoxes,
                        rankDeltas = deltas,
                        showWeeklyCeremony = showCeremony,
                        pendingVaultResults = computePendingVault(
                            state.currentUser,
                            fetchedMatches,
                            state.pastMatches,
                            state.userPredictions
                        )
                    )
                }
                val afterRefresh = _uiState.value
                val meUser = afterRefresh.currentUser
                val room = afterRefresh.roomState.roomCode
                if (meUser != null && room.isNotBlank() && repository.hasSyncServer()) {
                    repository.pushUserBolaoToRoom(
                        roomCode = room,
                        user = meUser,
                        predictions = afterRefresh.userPredictions,
                        equippedFrameId = afterRefresh.shopState.equippedFrameId,
                        equippedTitle = ShopCatalog.findById(afterRefresh.shopState.equippedTitleId)?.badgeText,
                        weeklyPoints = afterRefresh.userWeeklyPoints
                    )
                }
                if (appInForeground) syncRoomNow()
            } finally {
                _uiState.update { if (it.isRefreshing) it.copy(isRefreshing = false) else it }
            }
        }
    }

    private fun startLiveEngine() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(10_000L)
                tick++
                if (!appInForeground) {
                    // Em segundo plano só a ESPN, e só enquanto houver notificação para dar hoje.
                    val state = _uiState.value
                    // Sem permissão de notificação, nada a fazer em segundo plano: a volta para o app atualiza.
                    if (tick % 6 == 0 && notificationsAllowed() &&
                        shouldPollInBackground(state.matches, state.notificationSettings, lastEspnSuccessMillis, System.currentTimeMillis())
                    ) {
                        refreshLiveData()
                    }
                    continue
                }
                _uiState.update { state ->
                    val hasSimulatedLive = state.matches.any { it.status == MatchStatus.LIVE && !it.isLiveApi }
                    if (!hasSimulatedLive) {
                        state
                    } else {
                        val updated = state.matches.map { match ->
                            if (match.status == MatchStatus.LIVE && !match.isLiveApi) {
                                val nextMin = if (match.minute >= 90) 1 else match.minute + 1
                                match.copy(minute = nextMin)
                            } else {
                                match
                            }
                        }
                        state.copy(matches = updated)
                    }
                }
                if (tick % 6 == 0) {
                    refreshLiveData()
                } else if (tick % 3 == 0 && _uiState.value.roomState.isInRoom && repository.hasSyncServer()) {
                    syncRoomNow()
                }
            }
        }
    }

    // --- Room Code Management (Friends Only Need the Room Code!) ---

    fun createNewRoom() {
        val code = repository.generateRoomCode()
        joinRoom(code)
    }

    fun joinRoom(rawCode: String) {
        val clean = repository.saveRoomCode(rawCode)
        val hasServer = repository.hasSyncServer()
        // Trocar de sala deixa para trás o que não chegou à antiga; tocar "Entrar" de novo na mesma sala (o
        // campo já vem com o código dela) não apaga nada.
        val sameRoom = clean == _uiState.value.roomState.roomCode
        if (!sameRoom) chatOutbox.clear()
        if (clean.isEmpty()) repository.roomPushPending = false
        _uiState.update {
            it.copy(
                roomState = RoomState(clean),
                roomSyncStatus = buildRoomStatusText(clean, hasServer, null),
                chatMessages = mergeChatOutbox(repository.loadLocalChat(clean, it.currentUser?.id), chatOutbox.values).first,
                chatFailedIds = if (sameRoom) it.chatFailedIds else emptySet()
            )
        }
        viewModelScope.launch {
            if (clean.isNotEmpty()) {
                if (hasServer) pushMyBolao(clean)
                syncRoomNow()
                refreshChat()
                showBanner("Você entrou na sala $clean")
            } else {
                _uiState.update { state ->
                    state.copy(
                        participants = repository.buildLocalRealParticipants(
                            state.currentUser,
                            state.userPredictions
                        )
                    )
                }
                showBanner("Você saiu da sala")
            }
        }
    }

    fun leaveRoom() {
        joinRoom("")
    }

    fun setRoomPin(pin: String) {
        val clean = repository.saveRoomPin(pin)
        _uiState.update { it.copy(roomPin = clean) }
        showBanner(if (clean.isBlank()) "PIN da sala removido" else "PIN da sala aplicado")
        syncRoomNow()
        refreshChat()
    }

    fun dismissUpdateDialog() {
        _uiState.update {
            it.copy(
                availableUpdate = null,
                isDownloadingUpdate = false,
                updateDownloadProgress = 0f,
                updateError = null
            )
        }
    }

    fun startDownloadAndInstallUpdate() {
        val update = _uiState.value.availableUpdate ?: return
        if (_uiState.value.isDownloadingUpdate) return
        _uiState.update {
            it.copy(
                isDownloadingUpdate = true,
                updateDownloadProgress = 0f,
                updateError = null
            )
        }
        viewModelScope.launch {
            val result = AppUpdater.downloadAndInstallApk(
                context = getApplication(),
                apkUrl = update.apkDownloadUrl,
                onProgress = { pct ->
                    _uiState.update { it.copy(updateDownloadProgress = pct) }
                }
            )
            result.onSuccess {
                _uiState.update { it.copy(isDownloadingUpdate = false, updateDownloadProgress = 1f) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateError = err.message ?: "Falha ao baixar atualização."
                    )
                }
            }
        }
    }

    /**
     * Manda meus palpites e cosméticos para a sala. A pendência é gravada ANTES do envio (se o app fechar no
     * meio, a próxima abertura reenvia) e só sai se deu certo; o syncRoomNow reenvia o que ficou.
     * Um envio por vez: o seguinte lê o estado depois de o anterior terminar, então a sala nunca recebe um
     * retrato velho por cima de um novo, e a pendência fica com o resultado do mais novo.
     */
    private suspend fun pushMyBolao(room: String): Boolean = bolaoPushLock.withLock {
        val snap = _uiState.value
        val user = snap.currentUser ?: return@withLock false
        repository.roomPushPending = true
        val ok = repository.pushUserBolaoToRoom(
            room,
            user,
            snap.userPredictions,
            snap.shopState.equippedFrameId,
            ShopCatalog.findById(snap.shopState.equippedTitleId)?.badgeText,
            snap.userWeeklyPoints // ranking semanal (main): o reenvio manda o mesmo número
        )
        repository.roomPushPending = !ok
        ok
    }

    fun syncRoomNow() {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val state = _uiState.value
            val room = state.roomState.roomCode
            val hasServer = repository.hasSyncServer()

            if (room.isBlank() || !hasServer) {
                _uiState.update { cur ->
                    if (cur.roomState.roomCode != room) return@update cur
                    cur.copy(
                        participants = repository.buildLocalRealParticipants(
                            cur.currentUser,
                            cur.userPredictions
                        ),
                        roomSyncStatus = buildRoomStatusText(room, hasServer, null)
                    )
                }
                return@launch
            }

            if (repository.roomPushPending) pushMyBolao(room)
            val remoteList = repository.fetchRoomParticipants(room, state.currentUser?.id)
            _uiState.update { cur ->
                if (cur.roomState.roomCode != room) return@update cur
                if (remoteList != null) {
                    val merged = remoteList.toMutableList()
                    val me = cur.currentUser
                    if (me != null && merged.none { it.id == me.id }) {
                        val nowMs = System.currentTimeMillis()
                        merged.add(
                            FriendBolao(
                                id = me.id,
                                name = "${me.name} (Você)",
                                subtitle = "Sala $room • ${me.favoriteLeague.shortName}",
                                avatarColorHex = me.avatarColorHex,
                                predictions = cur.userPredictions,
                                isCurrentUser = true,
                                avatarImagePath = me.avatarImagePath,
                                equippedFrameId = cur.shopState.equippedFrameId,
                                equippedTitle = ShopCatalog.findById(cur.shopState.equippedTitleId)?.badgeText,
                                avatarPhotoBase64 = repository.encodeAvatarThumbnailBase64(me.avatarImagePath),
                                weeklyPoints = cur.userWeeklyPoints,
                                weekId = repository.currentIsoWeekId(),
                                joinedAt = repository.getOrCreateRoomJoinedAt(room, me.id),
                                lastActiveAt = nowMs
                            )
                        )
                    }
                    val ownerId = resolveRoomOwnerId(merged)
                    val withOwner = merged.map { it.copy(isRoomOwner = it.id == ownerId) }
                    val deltas = updateRanksAndNotify(withOwner, cur.matches)
                    cur.copy(
                        participants = withOwner,
                        roomSyncStatus = buildRoomStatusText(room, true, withOwner.size),
                        rankDeltas = deltas
                    )
                } else {
                    cur.copy(roomSyncStatus = "Sem conexão com o servidor da sala $room. Tente novamente.")
                }
            }
        }
    }

    fun removeParticipantFromRoom(targetUserId: String, targetName: String) {
        val state = _uiState.value
        val me = state.currentUser ?: return
        val room = state.roomState.roomCode
        if (room.isBlank() || targetUserId == me.id) return

        if (resolveRoomOwnerId(state.participants) != me.id) {
            showBanner("Apenas o dono da sala pode remover participantes.")
            return
        }

        viewModelScope.launch {
            val removed = repository.removeParticipantFromRoom(room, targetUserId, me.id)
            if (removed) {
                _uiState.update { cur ->
                    val remaining = cur.participants.filterNot { it.id == targetUserId }
                    val ownerId = resolveRoomOwnerId(remaining)
                    cur.copy(participants = remaining.map { it.copy(isRoomOwner = it.id == ownerId) })
                }
                showBanner("$targetName foi removido da sala.")
                syncRoomNow()
            } else {
                showBanner("Não foi possível remover $targetName. Tente novamente.")
            }
        }
    }

    private fun computePendingVault(
        user: UserAccount?,
        matches: List<Match>,
        pastMatches: List<Match>?,
        predictions: Map<String, Prediction>
    ): List<VaultMatchResult> {
        if (user == null) return emptyList()
        val claimed = repository.loadVaultClaimed(user.id)
        return buildPendingVaultResults(matches + pastMatches.orEmpty(), predictions, claimed)
    }

    fun openRoundVault() {
        if (_uiState.value.pendingVaultResults.isNotEmpty()) {
            _uiState.update { it.copy(isVaultOpen = true) }
        }
    }

    fun closeRoundVault(claim: Boolean) {
        val state = _uiState.value
        val user = state.currentUser
        val items = state.pendingVaultResults
        if (claim && user != null && items.isNotEmpty()) {
            repository.markVaultClaimed(user.id, items)
            val total = items.sumOf { it.points }
            _uiState.update {
                it.copy(
                    isVaultOpen = false,
                    pendingVaultResults = emptyList()
                )
            }
            showBanner("🏆 +$total pts resgatados no Cofre da Rodada!")
        } else {
            _uiState.update { it.copy(isVaultOpen = false) }
        }
    }

    // --- Authentication ---

    suspend fun login(email: String, password: String): Result<UserAccount> {
        val result = repository.loginUserCloud(email, password)
        result.onSuccess { user -> onUserAuthenticated(user) }
        return result
    }

    suspend fun register(
        name: String,
        email: String,
        password: String,
        avatarColorHex: Long,
        favoriteLeague: League
    ): Result<UserAccount> {
        val result = repository.registerUserCloud(name, email, password, avatarColorHex, favoriteLeague)
        result.onSuccess { user -> onUserAuthenticated(user) }
        return result
    }

    suspend fun resetPassword(email: String, accountName: String, newPassword: String): Result<UserAccount> {
        val result = repository.resetPasswordCloud(email, accountName, newPassword)
        result.onSuccess {
            _uiState.update { it.copy(savedAccounts = repository.getSavedAccountSummaries()) }
        }
        return result
    }

    private fun onUserAuthenticated(user: UserAccount) {
        pastMatchesDay = null // os anteriores carregados eram de outra conta (ou de ninguém)
        pastMatchesTriedAt = 0L
        val preds = repository.loadPredictions(user.id)
        val room = _uiState.value.roomState.roomCode
        val updatedShop = repository.creditMatchPoints(user.id, _uiState.value.matches, preds)
        val localChat = repository.loadLocalChat(room, user.id)
        val localParticipants = repository.buildLocalRealParticipants(user, preds)
        val weeklyPair = repository.recordWeeklyPointsAndCheckRollover(user, _uiState.value.matches, preds, localParticipants)
        _uiState.update { state ->
            state.copy(
                currentUser = user,
                userPredictions = preds,
                participants = localParticipants,
                shopState = updatedShop,
                chatMessages = localChat,
                dailyChallenges = computeDailyChallenges(user.id, state.matches, preds),
                userStats = computeUserStats(state.upcomingMatches.ifEmpty { state.matches }, preds),
                currentWeekLabel = repository.currentWeekLabel(),
                userWeeklyPoints = weeklyPair.first,
                lastWeekResult = weeklyPair.second,
                savedAccounts = repository.getSavedAccountSummaries(),
                pendingVaultResults = computePendingVault(user, state.matches, state.pastMatches, preds),
                isVaultOpen = false
            )
        }
        viewModelScope.launch {
            if (room.isNotBlank() && repository.hasSyncServer()) {
                pushMyBolao(room)
                syncRoomNow()
                refreshChat()
            }
        }
        loadPastMatches()
    }

    fun logout() {
        chatOutbox.clear() // o que não chegou à sala é de quem saiu: não aparece nem é reenviado na conta seguinte
        repository.logout()
        pastMatchesDay = null
        pastMatchesTriedAt = 0L
        _uiState.update { state ->
            state.copy(
                chatFailedIds = emptySet(),
                currentUser = null,
                userPredictions = emptyMap(),
                participants = repository.buildLocalRealParticipants(null, emptyMap()),
                shopState = UserShopState(),
                chatMessages = repository.loadLocalChat(state.roomState.roomCode, null),
                dailyChallenges = computeDailyChallenges(null, state.matches, emptyMap()),
                userStats = UserStats(),
                userWeeklyPoints = 0,
                savedAccounts = repository.getSavedAccountSummaries(),
                pendingVaultResults = emptyList(),
                isVaultOpen = false,
                streakState = StreakState(),
                pendingLootBoxes = 0,
                lastLootReward = null,
                rankDeltas = emptyMap()
            )
        }
    }

    fun updateProfile(name: String, avatarColorHex: Long, favoriteLeague: League): Result<UserAccount> {
        val current = _uiState.value.currentUser
            ?: return Result.failure(IllegalStateException("Nenhum usuário conectado."))
        val result = repository.updateUserProfile(current.id, name, avatarColorHex, favoriteLeague)
        result.onSuccess { updatedUser ->
            _uiState.update { state ->
                state.copy(
                    currentUser = updatedUser,
                    participants = state.participants.map { p ->
                        if (p.isCurrentUser) p.copy(
                            name = "${updatedUser.name} (Você)",
                            avatarColorHex = updatedUser.avatarColorHex
                        ) else p
                    },
                    savedAccounts = repository.getSavedAccountSummaries()
                )
            }
            showBanner("Perfil atualizado com sucesso")
            viewModelScope.launch {
                if (repository.hasSyncServer()) {
                    repository.pushRemoteUser(updatedUser)
                }
                val room = _uiState.value.roomState.roomCode
                if (room.isNotBlank() && repository.hasSyncServer()) {
                    pushMyBolao(room) // antes ia sem a moldura e o título equipados
                    syncRoomNow()
                }
            }
        }
        return result
    }

    fun updateProfilePhoto(uri: Uri) {
        val current = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                repository.saveProfilePhotoFromUri(current.id, uri)
            }
            if (savedPath == null) {
                // O aviso é para quem escolheu a foto, não para quem entrou depois.
                if (_uiState.value.currentUser?.id == current.id) showBanner("Não foi possível carregar a foto selecionada.")
                return@launch
            }
            val updated = repository.updateUserAvatarPhoto(current.id, savedPath) ?: return@launch
            val thumbBase64 = withContext(Dispatchers.IO) {
                repository.encodeAvatarThumbnailBase64(savedPath)
            }

            // Quem saiu da conta enquanto a foto era reduzida: a foto fica na conta dela, mas não reloga ninguém
            // (com o usuário de volta e os palpites zerados, o próximo palpite apagaria os dela).
            if (_uiState.value.currentUser?.id != current.id) return@launch
            _uiState.update { state ->
                state.copy(
                    currentUser = updated,
                    participants = state.participants.map { p ->
                        if (p.isCurrentUser) p.copy(
                            avatarImagePath = savedPath,
                            avatarPhotoBase64 = thumbBase64
                        ) else p
                    },
                    savedAccounts = repository.getSavedAccountSummaries()
                )
            }
            val snap = _uiState.value
            val room = snap.roomState.roomCode
            if (room.isNotBlank() && repository.hasSyncServer()) {
                repository.pushUserBolaoToRoom(
                    room,
                    updated,
                    snap.userPredictions,
                    snap.shopState.equippedFrameId,
                    ShopCatalog.findById(snap.shopState.equippedTitleId)?.badgeText,
                    snap.userWeeklyPoints,
                    avatarPhotoBase64 = thumbBase64
                )
            }
            showBanner("Foto de perfil atualizada!")
        }
    }

    fun removeProfilePhoto() {
        val current = _uiState.value.currentUser ?: return
        val updated = repository.updateUserAvatarPhoto(current.id, null) ?: return
        _uiState.update { state ->
            state.copy(
                currentUser = updated,
                participants = state.participants.map { p ->
                    if (p.isCurrentUser) p.copy(avatarImagePath = null, avatarPhotoBase64 = null) else p
                }
            )
        }
        viewModelScope.launch {
            val snap = _uiState.value
            val room = snap.roomState.roomCode
            if (room.isNotBlank() && repository.hasSyncServer()) {
                repository.pushUserBolaoToRoom(
                    room,
                    updated,
                    snap.userPredictions,
                    snap.shopState.equippedFrameId,
                    ShopCatalog.findById(snap.shopState.equippedTitleId)?.badgeText,
                    snap.userWeeklyPoints,
                    avatarPhotoBase64 = null
                )
            }
        }
        showBanner("Foto de perfil removida")
    }

    // --- Points Shop ---

    fun buyShopItem(itemId: String) {
        val user = _uiState.value.currentUser ?: return
        val item = ShopCatalog.findById(itemId) ?: return
        val result = repository.purchaseShopItem(user.id, item)
        result.onSuccess { newShop ->
            if (item.id == "powerup_ice_shield") {
                val updatedStreak = repository.loadStreakState(user.id)
                _uiState.update { it.copy(shopState = newShop, streakState = updatedStreak) }
                showBanner("Escudo de Gelo adicionado! (Total: ${updatedStreak.iceShields})")
            } else {
                _uiState.update { it.copy(shopState = newShop) }
                showBanner("Item adquirido: ${item.name}!")
            }
        }.onFailure { err ->
            showBanner(err.message ?: "Pontos insuficientes.")
        }
    }

    fun openMysteryLootBox(): LootBoxReward? {
        val user = _uiState.value.currentUser ?: return null
        val reward = repository.consumeMysteryLootBox(user.id) ?: return null
        val newShop = repository.loadShopState(user.id)
        val remaining = repository.loadPendingLootBoxes(user.id)
        _uiState.update {
            it.copy(
                shopState = newShop,
                pendingLootBoxes = remaining,
                lastLootReward = reward
            )
        }
        return reward
    }

    fun dismissWeeklyCeremony() {
        val weekLabel = _uiState.value.lastWeekResult?.weekLabel
        if (!weekLabel.isNullOrBlank()) {
            repository.markWeeklyCeremonySeen(weekLabel)
        }
        _uiState.update { it.copy(showWeeklyCeremony = false) }
    }

    fun sendLiveReaction(emoji: String) {
        val sender = _uiState.value.currentUser?.name ?: "Você"
        val event = LiveReactionEvent(
            id = reactionIdCounter.incrementAndGet(),
            emoji = emoji,
            senderName = sender
        )
        _uiState.update { it.copy(liveReactions = (it.liveReactions + event).takeLast(12)) }
        viewModelScope.launch {
            delay(3500L)
            dismissLiveReaction(event.id)
        }
    }

    fun dismissLiveReaction(id: Long) {
        _uiState.update { state ->
            state.copy(liveReactions = state.liveReactions.filterNot { it.id == id })
        }
    }

    private fun computeRanksMap(participants: List<FriendBolao>, matches: List<Match>): Map<String, Int> {
        if (participants.isEmpty()) return emptyMap()
        val sorted = participants.sortedByDescending { person ->
            if (person.weeklyPoints > 0) person.weeklyPoints
            else matches.sumOf { m -> calculatePredictionPoints(m, person.predictions[m.id]) }
        }
        return sorted.mapIndexed { idx, p -> p.id to (idx + 1) }.toMap()
    }

    private fun updateRanksAndNotify(participants: List<FriendBolao>, matches: List<Match>): Map<String, Int> {
        val newRanks = computeRanksMap(participants, matches)
        if (previousRanks.isEmpty()) {
            previousRanks = newRanks
            return emptyMap()
        }
        val deltas = newRanks.mapValues { (id, newRank) ->
            val oldRank = previousRanks[id] ?: newRank
            oldRank - newRank
        }
        val myId = _uiState.value.currentUser?.id
        if (myId != null) {
            val myDelta = deltas[myId] ?: 0
            val myNewRank = newRanks[myId]
            if (myDelta > 0 && myNewRank != null) {
                showBanner("🚀 Gol! Você passou e assumiu o #$myNewRank!")
            }
        }
        previousRanks = newRanks
        return deltas
    }

    fun equipShopItem(itemId: String) {
        val user = _uiState.value.currentUser ?: return
        val item = ShopCatalog.findById(itemId) ?: return
        val newShop = repository.equipShopItem(user.id, item)
        _uiState.update { it.copy(shopState = newShop) }
        showBanner("Equipado: ${item.name}")
        viewModelScope.launch {
            val room = _uiState.value.roomState.roomCode
            if (room.isNotBlank() && repository.hasSyncServer()) pushMyBolao(room)
        }
    }

    fun claimDailyChallenge(challengeId: String) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val challenge = state.dailyChallenges.firstOrNull { it.id == challengeId } ?: return
        if (challenge.claimed || challenge.progress < challenge.target) return
        repository.markChallengeClaimedToday(user.id, challengeId)
        val newShop = repository.creditBonusPoints(user.id, challengeId, challenge.rewardPoints)
        _uiState.update { cur ->
            cur.copy(
                shopState = newShop,
                dailyChallenges = computeDailyChallenges(user.id, cur.matches, cur.userPredictions)
            )
        }
        showBanner("Desafio resgatado: +${challenge.rewardPoints} pts!")
    }

    private fun computeUserStats(allMatches: List<Match>, predictions: Map<String, Prediction>): UserStats {
        val evaluated = allMatches.distinctBy { it.id }
            .filter { it.status != MatchStatus.SCHEDULED && predictions[it.id] != null }
        if (evaluated.isEmpty()) return UserStats()
        var exactHits = 0
        var outcomeHits = 0
        var currentStreak = 0
        var streakBroken = false
        evaluated.reversed().forEach { m ->
            val pred = predictions[m.id]
            val pts = calculatePredictionPoints(m, pred)
            val basePts = if (pred?.isJoker == true) pts / 2 else pts
            if (basePts == 10) exactHits++
            if (basePts >= 5) {
                outcomeHits++
                if (!streakBroken) currentStreak++
            } else {
                streakBroken = true
            }
        }
        val accuracy = (outcomeHits * 100) / evaluated.size
        return UserStats(
            exactHits = exactHits,
            outcomeHits = outcomeHits,
            totalEvaluated = evaluated.size,
            currentStreak = currentStreak,
            accuracyPercent = accuracy
        )
    }

    private fun computeDailyChallenges(
        userId: String?,
        todayMatches: List<Match>,
        predictions: Map<String, Prediction>
    ): List<DailyChallenge> {
        val claimed = if (userId != null) repository.loadClaimedChallengesToday(userId) else emptySet()
        val todayIds = todayMatches.map { it.id }.toSet()
        val todayPredCount = predictions.keys.count { it in todayIds }
        val sentChat = userId != null && repository.hasSentChatToday(userId)
        val hitToday = todayMatches.count { m ->
            creditablePredictionPoints(m, predictions[m.id]) >= 5
        }
        return listOf(
            DailyChallenge(
                id = "pred_3_today",
                title = "Palpite em 3 jogos hoje",
                description = "Registre palpites em pelo menos 3 partidas de hoje.",
                rewardPoints = 10,
                progress = todayPredCount.coerceAtMost(3),
                target = 3,
                claimed = "pred_3_today" in claimed
            ),
            DailyChallenge(
                id = "send_chat",
                title = "Mande uma mensagem no chat",
                description = "Participe da resenha enviando 1 mensagem no grupo.",
                rewardPoints = 5,
                progress = if (sentChat) 1 else 0,
                target = 1,
                claimed = "send_chat" in claimed
            ),
            DailyChallenge(
                id = "hit_1_result",
                title = "Acerte 1 resultado ou cravada",
                description = "Pontue em uma partida encerrada hoje.",
                rewardPoints = 15,
                progress = if (hitToday > 0) 1 else 0,
                target = 1,
                claimed = "hit_1_result" in claimed
            )
        )
    }

    // --- Chat / Bate-Papo ---

    fun refreshChat() {
        val gen = ++chatFetchStarted
        viewModelScope.launch {
            val state = _uiState.value
            val room = state.roomState.roomCode
            val userId = state.currentUser?.id
            if (room.isBlank() || !repository.hasSyncServer()) {
                _uiState.update { cur ->
                    if (cur.roomState.roomCode != room) return@update cur
                    cur.copy(chatMessages = repository.loadLocalChat(room, cur.currentUser?.id))
                }
                return@launch
            }
            val remote = repository.fetchRoomChat(room, userId)
            // Resposta velha (uma busca começada depois já foi aplicada) não some com a mensagem que acabou de chegar.
            if (remote != null && gen > chatFetchApplied) {
                chatFetchApplied = gen
                repository.saveLocalChat(room, remote)
                if (_uiState.value.roomState.roomCode != room) return@launch
                val (merged, arrived) = mergeChatOutbox(remote, chatOutbox.values)
                chatOutbox.keys.removeAll(arrived)
                _uiState.update { cur ->
                    cur.copy(
                        chatMessages = merged.map { it.copy(isCurrentUser = it.senderId == cur.currentUser?.id) },
                        chatFailedIds = cur.chatFailedIds - arrived
                    )
                }
            }
        }
    }

    fun sendChatMessage(rawText: String) {
        val text = rawText.trim().take(500)
        if (text.isEmpty()) return
        val state = _uiState.value
        val user = state.currentUser ?: return
        val room = state.roomState.roomCode
        val title = ShopCatalog.findById(state.shopState.equippedTitleId)?.badgeText
        val flair = ShopCatalog.findById(state.shopState.equippedFlairId)?.badgeText
        val msg = ChatMessage(
            id = "msg_${user.id}_${System.currentTimeMillis()}",
            senderId = user.id,
            senderName = user.name,
            senderAvatarColorHex = user.avatarColorHex,
            senderTitle = title,
            senderFlair = flair,
            text = text,
            timestampMillis = System.currentTimeMillis(),
            isCurrentUser = true
        )
        val serverRoom = room.isNotBlank() && repository.hasSyncServer()
        val updatedList = (state.chatMessages + msg).takeLast(100)
        // Na sala com servidor, a cópia local só guarda o que o servidor confirmou (chega pelo refreshChat).
        if (!serverRoom) repository.saveLocalChat(room, updatedList)
        repository.markChatSentToday(user.id)
        _uiState.update { cur ->
            cur.copy(
                chatMessages = updatedList,
                dailyChallenges = computeDailyChallenges(user.id, cur.matches, cur.userPredictions)
            )
        }

        if (serverRoom) {
            chatOutbox[msg.id] = msg
            deliverChat(room, msg)
        }
    }

    /**
     * Manda uma mensagem do outbox. Se falhar, ela fica na conversa marcada "não enviada" e o toque reenvia
     * com o mesmo id: se a primeira tiver chegado sem resposta, o id repetido vira uma mensagem só.
     */
    private fun deliverChat(room: String, msg: ChatMessage) {
        _uiState.update { it.copy(chatFailedIds = it.chatFailedIds - msg.id) }
        viewModelScope.launch {
            val ok = repository.pushRoomChatMessage(room, msg)
            // Sai do outbox quando aparecer na lista do servidor (refreshChat), não pelo "ok" do POST. Falha só
            // marca o que ainda está no outbox: trocou de sala, ou o servidor já mostrou a mensagem, não marca.
            if (ok) {
                refreshChat()
            } else if (_uiState.value.roomState.roomCode == room && msg.id in chatOutbox) {
                _uiState.update { it.copy(chatFailedIds = it.chatFailedIds + msg.id) }
                showBanner("Mensagem não enviada: sem conexão com a sala. Toque nela para reenviar.")
            }
        }
    }

    fun retryChatMessage(id: String) {
        if (id !in _uiState.value.chatFailedIds) return // já está sendo enviada
        val msg = chatOutbox[id] ?: return
        deliverChat(_uiState.value.roomState.roomCode, msg)
    }

    fun sendQuickReaction(reactionText: String) {
        sendChatMessage(reactionText)
    }

    fun setChatScreenVisible(visible: Boolean) {
        chatScreenVisible = visible
        if (visible && appInForeground) startChatPolling() else stopChatPolling()
    }

    /**
     * Chamado pela Activity em onStart/onStop. Ao sair do app, para o chat (consultava a cada 5 s se a aba
     * do chat ficasse aberta) e a sala; ao voltar, atualiza na hora em vez de esperar o próximo ciclo.
     */
    fun onAppVisibilityChanged(foreground: Boolean) {
        if (foreground == appInForeground) return
        appInForeground = foreground
        if (foreground) {
            refreshLiveData()
            if (chatScreenVisible) startChatPolling()
        } else {
            stopChatPolling()
        }
    }

    private fun notificationsAllowed(): Boolean =
        androidx.core.app.NotificationManagerCompat.from(getApplication<Application>()).areNotificationsEnabled()

    private fun startChatPolling() {
        if (chatPollingJob?.isActive == true) return
        chatPollingJob = viewModelScope.launch {
            while (true) {
                refreshChat()
                delay(5_000L)
            }
        }
    }

    private fun stopChatPolling() {
        chatPollingJob?.cancel()
        chatPollingJob = null
    }

    fun selectTheme(themeId: String, themeName: String) {
        repository.saveSelectedThemeId(themeId)
        _uiState.update { it.copy(selectedThemeId = themeId) }
        showBanner("Tema aplicado: $themeName")
    }

    // --- League & Predictions ---

    fun selectLeague(league: League) {
        _uiState.update { it.copy(selectedLeague = league) }
    }

    fun savePrediction(matchId: String, homeScore: Int, awayScore: Int, isJoker: Boolean? = null) {
        val stateSnap = _uiState.value
        val user = stateSnap.currentUser ?: return
        val allKnownMatches = (stateSnap.upcomingMatches + stateSnap.matches).distinctBy { it.id }
        val targetMatch = allKnownMatches.firstOrNull { it.id == matchId }
        if (targetMatch != null && isPredictionLocked(targetMatch)) {
            showBanner("Palpite travado: o jogo já começou!")
            return
        }

        val clampedHome = homeScore.coerceIn(0, 15)
        val clampedAway = awayScore.coerceIn(0, 15)
        // null = só o placar mudou: mantém o Coringa que já estava no palpite (igual ao iOS)
        val finalJoker = isJoker ?: stateSnap.userPredictions[matchId]?.isJoker ?: false
        val targetDayOffset = targetMatch?.dayOffset ?: 0
        val sameDayMatches = allKnownMatches.filter { it.dayOffset == targetDayOffset }
        if (finalJoker && lockedJokerOfDay(matchId, sameDayMatches, stateSnap.userPredictions) != null) {
            showBanner("Seu Coringa de hoje já está num jogo que começou: ele não muda mais de lugar.")
            return
        }
        val sameDayIds = sameDayMatches.map { it.id }.toSet()

        val updatedPreds = stateSnap.userPredictions.toMutableMap().apply {
            if (finalJoker) {
                sameDayIds.forEach { id ->
                    val existing = this[id]
                    if (existing != null && existing.isJoker && id != matchId) {
                        this[id] = existing.copy(isJoker = false)
                    }
                }
            }
            put(matchId, Prediction(matchId, clampedHome, clampedAway, finalJoker))
        }
        repository.savePredictions(user.id, updatedPreds)
        // A Cerimônia promete +5 pts no 1º palpite da semana, no saldo da loja (o creditMatchPoints abaixo relê o saldo).
        val startBonus = repository.creditWeeklyStartBonus(user.id) != null
        // Dias com jogo dos últimos 7 dias (os encerrados, cada um no dia em que começou), para a sequência saber se
        // algum ficou sem palpite. ponytail: sem os anteriores carregados (ESPN fora, ou ainda chegando na abertura)
        // e antes da janela de 7 dias, o dia não é julgado e a sequência segue; julgar quando eles chegarem, se pesar.
        val dayFormat = SimpleDateFormat("yyyyMMdd", Locale.US)
        val matchDays = stateSnap.pastMatches.orEmpty().filter { it.kickoffEpochMillis > 0 }
            .groupBy({ dayFormat.format(Date(it.kickoffEpochMillis)) }, { it.id })
        val updatedStreak = repository.recordPredictionStreak(user.id, todayKey(), matchDays, updatedPreds.keys)
        _uiState.update { state ->
            val updatedShop = repository.creditMatchPoints(user.id, state.matches, updatedPreds, state.goldenMatchId)
            val weeklyPair = repository.recordWeeklyPointsAndCheckRollover(
                user,
                state.matches,
                updatedPreds,
                state.participants,
                state.goldenMatchId
            )
            val stats = computeUserStats(state.upcomingMatches.ifEmpty { state.matches }, updatedPreds)
            val pendingBoxes = repository.syncLootMilestones(user.id, stats.exactHits)
            state.copy(
                userPredictions = updatedPreds,
                shopState = updatedShop,
                userWeeklyPoints = weeklyPair.first,
                lastWeekResult = weeklyPair.second,
                dailyChallenges = computeDailyChallenges(user.id, state.matches, updatedPreds),
                userStats = stats,
                streakState = updatedStreak,
                pendingLootBoxes = pendingBoxes,
                participants = if (state.roomState.isInRoom && repository.hasSyncServer()) {
                    state.participants.map { p ->
                        if (p.isCurrentUser) p.copy(
                            predictions = updatedPreds,
                            weeklyPoints = weeklyPair.first
                        ) else p
                    }
                } else {
                    repository.buildLocalRealParticipants(user, updatedPreds)
                }
            )
        }
        showBanner(
            (if (finalJoker) "Palpite Coringa 2x salvo: $clampedHome x $clampedAway"
            else "Palpite salvo: $clampedHome x $clampedAway") + if (startBonus) " • +5 pts de largada na loja" else ""
        )

        viewModelScope.launch {
            val room = _uiState.value.roomState.roomCode
            if (room.isNotBlank() && repository.hasSyncServer()) {
                if (pushMyBolao(room)) syncRoomNow()
                else showBanner("Palpite salvo no celular, mas não chegou à sala (sem conexão). Tento de novo sozinho.")
            }
        }
    }

    fun toggleJoker(matchId: String) {
        val stateSnap = _uiState.value
        val targetMatch = (stateSnap.upcomingMatches + stateSnap.matches).firstOrNull { it.id == matchId }
        if (targetMatch != null && isPredictionLocked(targetMatch)) {
            showBanner("Palpite travado: o jogo já começou!")
            return
        }
        val existing = stateSnap.userPredictions[matchId]
        if (existing == null) {
            showBanner("Salve um placar antes de ativar o Coringa 2x!")
            return
        }
        savePrediction(matchId, existing.homeScore, existing.awayScore, !existing.isJoker)
    }

    // --- Notifications ---

    fun toggleLeagueNotification(league: League, enabled: Boolean) {
        repository.saveNotificationToggle(league, enabled)
        _uiState.update { state ->
            val updatedMap = state.notificationSettings.enabledLeagues.toMutableMap().apply {
                put(league, enabled)
            }
            state.copy(notificationSettings = NotificationSettings(updatedMap))
        }
        showBanner(
            if (enabled) "Notificações ativadas para ${league.displayName}"
            else "Notificações silenciadas para ${league.displayName}"
        )
    }

    private fun triggerMatchStartedNotification(match: Match) {
        val settings = _uiState.value.notificationSettings
        notificationManager.notifyMatchStarted(match, settings)
        if (settings.isEnabled(match.league)) {
            showBanner("Bola rolando (${match.league.shortName}): ${match.homeTeam.shortName} x ${match.awayTeam.shortName}")
        }
    }

    fun simulateMatchStart(league: League = _uiState.value.selectedLeague) {
        val target = _uiState.value.matches.firstOrNull {
            it.league == league && it.status == MatchStatus.SCHEDULED
        } ?: _uiState.value.matches.firstOrNull { it.league == league } ?: return

        val startedMatch = target.copy(status = MatchStatus.LIVE, minute = 1)
        _uiState.update { state ->
            val updatedList = state.matches.map { if (it.id == target.id) startedMatch else it }
            state.copy(matches = updatedList)
        }

        val settings = _uiState.value.notificationSettings
        if (settings.isEnabled(league)) {
            notificationManager.notifyMatchStarted(startedMatch, settings)
            showBanner("Jogo iniciado (${league.displayName}): ${startedMatch.homeTeam.name} x ${startedMatch.awayTeam.name}")
        } else {
            showBanner("Jogo iniciado, mas alertas de ${league.shortName} estão desligados")
        }
    }

    fun simulateGoal(matchId: String? = null) {
        val state = _uiState.value
        val target = (matchId?.let { id -> state.matches.firstOrNull { it.id == id } }
            ?: state.matches.firstOrNull { it.status == MatchStatus.LIVE }
            ?: state.matches.firstOrNull()) ?: return

        val isHome = (System.currentTimeMillis() % 2L == 0L)
        val scorers = scorersByLeague[target.league] ?: listOf("Craque")
        val scorer = scorers[(System.currentTimeMillis() % scorers.size).toInt()]
        val newMinute = if (target.minute == 0) 12 else (target.minute + 1).coerceAtMost(90)

        val updatedMatch = target.copy(
            status = MatchStatus.LIVE,
            minute = newMinute,
            homeScore = if (isHome) target.homeScore + 1 else target.homeScore,
            awayScore = if (!isHome) target.awayScore + 1 else target.awayScore,
            lastScorer = scorer
        )

        _uiState.update { cur ->
            val updatedMatches = cur.matches.map { if (it.id == target.id) updatedMatch else it }
            cur.copy(
                matches = updatedMatches,
                lastUpdated = currentTimeString()
            )
        }

        emitGoalEvent(updatedMatch, isHome, scorer)
    }

    private fun emitGoalEvent(match: Match, isHome: Boolean, scorer: String) {
        val event = GoalEvent(
            id = goalEventIdCounter.incrementAndGet(),
            match = match,
            scoringTeamName = if (isHome) match.homeTeam.name else match.awayTeam.name,
            isHomeTeam = isHome,
            scorerName = scorer,
            minute = match.minute.coerceAtLeast(1)
        )
        notificationManager.notifyGoalScored(event, _uiState.value.notificationSettings)
        _uiState.update { it.copy(activeGoalEvent = event) }
    }

    fun dismissGoalAnimation() {
        _uiState.update { it.copy(activeGoalEvent = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(inAppBanner = null) }
    }

    private fun showBanner(message: String) {
        _uiState.update { it.copy(inAppBanner = message) }
        viewModelScope.launch {
            delay(4000L)
            _uiState.update { if (it.inAppBanner == message) it.copy(inAppBanner = null) else it }
        }
    }
}
