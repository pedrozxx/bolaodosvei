import Foundation
import SwiftUI
import UserNotifications

@MainActor
final class BolaoViewModel: ObservableObject {
    private let repository = AppRepository()

    // Auth & Profile
    @Published var currentUser: UserAccount?
    @Published var authError: String?

    // Theme & Notifications
    @Published var notificationSettings: NotificationSettings = NotificationSettings()

    // Matches & Standings
    @Published var matches: [Match] = []
    @Published var upcomingMatches: [Match] = []
    @Published var standingsByLeague: [League: [StandingRow]] = [:]
    /// Ligas cuja classificação veio da ESPN nesta sessão; as outras ainda mostram a tabela de exemplo.
    @Published var liveStandingLeagues: Set<League> = []
    @Published var selectedLeague: League? = nil
    @Published var selectedStandingsLeague: League = .brasileirao
    @Published var selectedDayFilter: MatchDayFilter = .today {
        didSet { if selectedDayFilter == .past { loadPastMatches(fromUser: true) } }
    }
    /// Jogos encerrados dos últimos 7 dias (filtro "Anteriores"); nil = ainda não carregou.
    @Published var pastMatches: [Match]?
    @Published var isLoadingPastMatches = false
    /// Dia em que os anteriores foram carregados por completo; muda à meia-noite e força nova busca.
    private var pastMatchesDay: Date?
    /// Última busca automática: carga incompleta (liga sem resposta, jogo ainda ao vivo) tenta de novo, mas não a cada minuto.
    private var pastMatchesTriedAt: Date?
    @Published var isRefreshingMatches: Bool = false

    // Predictions, Weekly Cycle & Stats
    @Published var predictions: [String: Prediction] = [:]
    @Published var userStats: UserStats = UserStats()
    @Published var streakState: StreakState = StreakState()
    @Published var goldenMatchId: String? = nil
    @Published var weeklyPoints: Int = 0
    @Published var currentWeekLabel: String = ""
    @Published var lastWeekResult: LastWeekResult?
    @Published var showWeeklyCeremony: Bool = false

    // Live Rank Deltas, Reactions & Mystery Loot
    @Published var rankDeltas: [String: Int] = [:]
    private var previousRanks: [String: Int] = [:]
    @Published var liveReactions: [LiveReactionEvent] = []
    @Published var pendingLootBoxes: Int = 0
    @Published var lastLootReward: LootBoxReward? = nil

    // Shop & Daily Challenges
    @Published var shopState: UserShopState = UserShopState()
    @Published var dailyChallenges: [DailyChallenge] = []

    // Room & Friends
    @Published var roomCode: String = ""
    @Published var roomPin: String = ""
    @Published var friends: [FriendBolao] = []
    @Published var isSyncingRoom: Bool = false
    @Published var syncStatusText: String?

    // Chat
    @Published var chatMessages: [ChatMessage] = []
    @Published var isSendingChat: Bool = false
    /// Mensagens minhas que não chegaram à sala: o chat mostra "não enviada · toque para reenviar".
    @Published var chatFailedIds: Set<String> = []
    /// Mensagens minhas que ainda não chegaram à sala (enviando ou falharam): ficam na conversa até chegar.
    private var chatOutbox: [String: ChatMessage] = [:]
    /// Buscas do chat: a resposta de uma busca mais velha que a última aplicada é descartada.
    private var chatFetchStarted = 0
    private var chatFetchApplied = 0
    /// Último envio do meu bolão: o próximo espera ele terminar (ver pushMyBolao).
    private var bolaoPushTail: Task<Bool, Never>?
    private var chatPollingTask: Task<Void, Never>?
    private var liveUpdateTask: Task<Void, Never>?
    /// Quando a lista de jogos veio da ESPN: o dayOffset é calculado na busca e envelhece à meia-noite.
    private var matchesFetchedAt: Date?

    // Feedback Banner, Cofre da Rodada & Auto-Update
    @Published var bannerMessage: String?
    @Published var availableUpdate: AppUpdateInfo?
    @Published var pendingVaultResults: [VaultMatchResult] = []
    @Published var isVaultOpen: Bool = false
    private var bannerDismissTask: Task<Void, Never>?

    /// Tema de clube escolhido em Configurações (vale para o aparelho, como no Android).
    @Published var selectedThemeId: String = BolaoViewModel.savedThemeId() {
        didSet { ActiveTheme.preset = ClubThemesCatalog.findById(selectedThemeId) }
    }

    var activeTheme: AppThemePreset { ClubThemesCatalog.findById(selectedThemeId) }
    /// O nome que a UI da v1.2 usa: o tema completo (cor de destaque, sigla, fundo e cores).
    var selectedTheme: AppThemePreset { activeTheme }

    /// Configurações aberta (pela engrenagem ou pelo atalho "Tema do Clube"); fica fora do .id do tema.
    @Published var showSettings = false

    /// Tema salvo. Quem vinha dos 5 temas da v1.2 (chave antiga) cai no mesmo clube entre os 68.
    private static func savedThemeId() -> String {
        let defaults = UserDefaults.standard
        if let id = defaults.string(forKey: "selected_theme_id") { return id }
        switch defaults.string(forKey: "selected_club_theme_id") {
        case "flamengo": return "bra_fla"
        case "palmeiras": return "bra_pal"
        case "real_madrid": return "esp_rma"
        default: return ClubThemesCatalog.defaultTheme.id
        }
    }

    func selectTheme(_ theme: AppThemePreset) {
        UserDefaults.standard.set(theme.id, forKey: "selected_theme_id")
        selectedThemeId = theme.id
        showBanner("Tema aplicado: \(theme.name)")
    }

    init() {
        ActiveTheme.preset = ClubThemesCatalog.findById(selectedThemeId)
        bootstrap()
    }

    private func bootstrap() {
        let user = repository.getCurrentUser()
        let savedRoom = repository.loadRoomCode()
        currentUser = user
        roomCode = savedRoom
        roomPin = repository.loadRoomPin()
        notificationSettings = repository.loadNotificationSettings()
        currentWeekLabel = repository.currentWeekLabel()
        lastWeekResult = repository.loadLastWeekResult()
        selectedStandingsLeague = user?.favoriteLeague ?? .brasileirao

        let initialMatches = repository.defaultMatches()
        matches = initialMatches.filter { $0.dayOffset == 0 || $0.isLiveNow }
        upcomingMatches = initialMatches

        var initialStandings: [League: [StandingRow]] = [:]
        for league in League.allCases {
            initialStandings[league] = repository.defaultStandings(for: league)
        }
        standingsByLeague = initialStandings

        if let user = user {
            predictions = repository.loadPredictions(userId: user.id)
            shopState = repository.loadShopState(userId: user.id)
            streakState = repository.loadStreakState(userId: user.id)
        }
        goldenMatchId = selectGoldenMatchId(matches: matches, todayKey: repository.currentTodayKey())
        if let lw = lastWeekResult, repository.loadLastCeremonyWeekLabel() != lw.weekLabel {
            showWeeklyCeremony = true
        }
        chatMessages = repository.loadLocalChat(roomCode: savedRoom, currentUserId: user?.id)
        rebuildFriendsAndStats()

        liveUpdateTask = Task {
            await refreshLiveData()
            loadPastMatches() // credita jogo que terminou depois da meia-noite
            if !savedRoom.isEmpty {
                await syncRoom()
            }
            // Mesmo ritmo do Android (startLiveEngine): sala a cada 30 s, placares a cada 60 s.
            // Como lá: o laço só regrava o participante na sala quando o último envio falhou (roomPushPending)
            // e não baixa o chat (o chat tem o próprio polling enquanto a tela está aberta).
            var tick = 0
            while true {
                do { try await Task.sleep(nanoseconds: 30_000_000_000) } catch { break }
                tick += 1
                if tick % 2 == 0 { await refreshLiveData() }
                await refreshRoomParticipants()
            }
        }

        Task {
            await checkForAppUpdate()
        }
    }

    func checkForAppUpdate() async {
        let currentVersion = (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? "1.0.0"
        if let update = await repository.checkLatestRelease(currentVersion: currentVersion),
           isNewerVersion(update.latestVersion, than: currentVersion) {
            availableUpdate = update
        }
    }

    func dismissUpdateDialog() {
        availableUpdate = nil
    }

    var currentUserRank: Int {
        let sorted = friends.sorted { lhs, rhs in
            let lPts = lhs.weeklyPoints > 0 ? lhs.weeklyPoints : matches.reduce(0) { $0 + calculatePredictionPoints(match: $1, prediction: lhs.predictions[$1.id]) }
            let rPts = rhs.weeklyPoints > 0 ? rhs.weeklyPoints : matches.reduce(0) { $0 + calculatePredictionPoints(match: $1, prediction: rhs.predictions[$1.id]) }
            return lPts > rPts
        }
        if let idx = sorted.firstIndex(where: { $0.isCurrentUser }) {
            return idx + 1
        }
        return 1
    }

    func refreshPendingVault() {
        guard let user = currentUser else {
            pendingVaultResults = []
            isVaultOpen = false
            return
        }
        let claimed = repository.loadVaultClaimed(userId: user.id)
        pendingVaultResults = buildPendingVaultResults(
            matches: matches + (pastMatches ?? []),
            predictions: predictions,
            alreadyClaimed: claimed
        )
    }

    func openRoundVault() {
        if !pendingVaultResults.isEmpty {
            isVaultOpen = true
        }
    }

    func closeRoundVault(claim: Bool) {
        if claim, let user = currentUser, !pendingVaultResults.isEmpty {
            let total = pendingVaultResults.reduce(0) { $0 + $1.points }
            repository.markVaultClaimed(userId: user.id, items: pendingVaultResults)
            pendingVaultResults = []
            isVaultOpen = false
            showBanner("🏆 +\(total) pts resgatados no Cofre da Rodada!")
        } else {
            isVaultOpen = false
        }
    }

    // MARK: - Banner Helper

    func showBanner(_ text: String) {
        bannerMessage = text
        bannerDismissTask?.cancel()
        bannerDismissTask = Task {
            try? await Task.sleep(nanoseconds: 3_000_000_000)
            if !Task.isCancelled {
                bannerMessage = nil
            }
        }
    }

    // MARK: - Theme & Local Kickoff Notifications (UNUserNotificationCenter)

    func toggleLeagueNotification(_ league: League, enabled: Bool) {
        notificationSettings.enabledLeagues[league] = enabled
        repository.saveNotificationToggle(league: league, enabled: enabled)
        schedulePreMatchNotifications()
    }

    func schedulePreMatchNotifications() {
        let center = UNUserNotificationCenter.current()
        center.requestAuthorization(options: [.alert, .sound, .badge]) { [weak self] granted, _ in
            guard granted else { return }
            Task { @MainActor [weak self] in
                guard let self else { return }
                let pending = await center.pendingNotificationRequests()
                let kickoffIds = pending.map(\.identifier).filter { $0.hasPrefix("bolao_kickoff_") }
                if !kickoffIds.isEmpty {
                    center.removePendingNotificationRequests(withIdentifiers: kickoffIds)
                }

                let cal = Calendar.current
                let now = Date()
                let scheduled = self.upcomingMatches
                    .filter { $0.status == .scheduled && self.notificationSettings.isEnabled($0.league) && $0.dayOffset <= 1 }
                    .prefix(20)

                for match in scheduled {
                    let parts = match.kickoffTime.split(separator: ":").compactMap { Int($0) }
                    guard parts.count == 2 else { continue }
                    guard let baseDay = cal.date(byAdding: .day, value: match.dayOffset, to: cal.startOfDay(for: now)),
                          let kickoffDate = cal.date(bySettingHour: parts[0], minute: parts[1], second: 0, of: baseDay),
                          let reminderDate = cal.date(byAdding: .minute, value: -15, to: kickoffDate),
                          reminderDate > now else {
                        continue
                    }

                    let content = UNMutableNotificationContent()
                    content.title = "⚽ \(match.homeTeam.shortName) x \(match.awayTeam.shortName) em 15 min!"
                    let hasPred = self.predictions[match.id] != nil
                    content.body = hasPred
                        ? "Seu palpite está salvo (\(match.league.shortName)). Boa sorte!"
                        : "Falta seu palpite no \(match.league.shortName)! Trava no apito inicial."
                    content.sound = .default

                    let comps = cal.dateComponents([.year, .month, .day, .hour, .minute], from: reminderDate)
                    let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
                    let req = UNNotificationRequest(
                        identifier: "bolao_kickoff_\(match.id)",
                        content: content,
                        trigger: trigger
                    )
                    try? await center.add(req)
                }
            }
        }
    }

    // MARK: - Auth

    func login(email: String, password: String) {
        authError = nil
        switch repository.loginUser(email: email, password: password) {
        case .success(let user):
            currentUser = user
            selectedStandingsLeague = user.favoriteLeague
            predictions = repository.loadPredictions(userId: user.id)
            shopState = repository.loadShopState(userId: user.id)
            chatMessages = repository.loadLocalChat(roomCode: roomCode, currentUserId: user.id)
            rebuildFriendsAndStats()
            Task { await syncRoom() }
            pastMatchesDay = nil // os anteriores carregados eram de outra conta (ou de ninguém)
            pastMatchesTriedAt = nil
            loadPastMatches()
        case .failure(let err):
            authError = err.localizedDescription
        }
    }

    func register(
        name: String,
        email: String,
        password: String,
        avatarColorHex: UInt64,
        favoriteLeague: League
    ) {
        authError = nil
        switch repository.registerUser(
            name: name,
            email: email,
            password: password,
            avatarColorHex: avatarColorHex,
            favoriteLeague: favoriteLeague
        ) {
        case .success(let user):
            currentUser = user
            selectedStandingsLeague = user.favoriteLeague
            predictions = [:]
            shopState = repository.loadShopState(userId: user.id)
            chatMessages = repository.loadLocalChat(roomCode: roomCode, currentUserId: user.id)
            rebuildFriendsAndStats()
            Task { await syncRoom() }
            pastMatchesDay = nil // os anteriores carregados eram de outra conta (ou de ninguém)
            pastMatchesTriedAt = nil
            loadPastMatches()
        case .failure(let err):
            authError = err.localizedDescription
        }
    }

    func logout() {
        chatPollingTask?.cancel()
        clearChatOutbox() // o que não chegou à sala é de quem saiu: não aparece nem é reenviado na conta seguinte
        repository.logout()
        pastMatchesDay = nil
        pastMatchesTriedAt = nil
        currentUser = nil
        predictions = [:]
        shopState = UserShopState()
        friends = []
        weeklyPoints = 0
        authError = nil
        pendingVaultResults = []
        isVaultOpen = false
    }

    /// Salva o perfil; devolve se deu certo (a tela de Configurações só fecha nesse caso).
    @discardableResult
    func updateProfile(name: String, colorHex: UInt64, favoriteLeague: League) -> Bool {
        guard let user = currentUser else { return false }
        switch repository.updateUserProfile(
            userId: user.id,
            newName: name,
            newColorHex: colorHex,
            newFavoriteLeague: favoriteLeague
        ) {
        case .success(let updated):
            currentUser = updated
            // A própria linha da sala só é criada se não existir: sai e volta com o nome e a cor novos
            // (o Android atualiza a linha na hora do mesmo jeito).
            friends.removeAll { $0.id == updated.id }
            rebuildFriendsAndStats()
            showBanner("Perfil atualizado!")
            Task { await syncRoom() }
            return true
        case .failure(let err):
            showBanner(err.localizedDescription)
            return false
        }
    }

    /// Salva a foto na conta de quem a escolheu (`userId`, pego na hora da escolha). Se a pessoa saiu da conta
    /// enquanto a foto baixava ou era reduzida, a foto fica na conta dela, mas ninguém é relogado nem avisado.
    func saveAvatarPhoto(data: Data, userId: String) {
        let repository = self.repository
        Task {
            // Reduzir a foto é trabalho pesado: fora da thread principal, para a tela não travar.
            let path = await Task.detached(priority: .userInitiated) {
                repository.saveProfilePhotoData(userId: userId, imageData: data)
            }.value
            let updated = path.flatMap { repository.updateUserAvatarPhoto(userId: userId, photoPath: $0) }
            guard currentUser?.id == userId else { return }
            guard let updated else {
                showBanner("Não foi possível salvar a foto.")
                return
            }
            currentUser = updated
            rebuildFriendsAndStats()
            showBanner("Foto de perfil atualizada!")
            // A foto também vai para a sala (aparece no ranking), como na main
            if !roomCode.isEmpty {
                await syncRoom()
            }
        }
    }

    // MARK: - Live Matches & Standings

    /// Busca os encerrados dos últimos 7 dias e credita os pontos que faltavam. Chamada na abertura, a cada
    /// atualização (não faz nada se já carregou hoje) e ao abrir "Anteriores" (`fromUser`: só aí a falha vira
    /// aviso). Carga parcial é mostrada e tentada de novo depois. Igual ao Android.
    func loadPastMatches(fromUser: Bool = false) {
        if isLoadingPastMatches { return }
        if let day = pastMatchesDay, Calendar.current.isDateInToday(day) { return }
        // Sozinho (sem ser o toque no filtro): só com alguém logado para creditar, e uma vez a cada 10 min. Igual ao Android.
        if !fromUser {
            if currentUser == nil { return }
            if let tried = pastMatchesTriedAt, Date().timeIntervalSince(tried) < 10 * 60 { return }
        }
        pastMatchesTriedAt = Date()
        isLoadingPastMatches = true
        let startedAt = Date() // antes da busca: uma busca que atravessa a meia-noite não marca o dia seguinte
        Task {
            if let past = await repository.fetchPastMatches() {
                pastMatches = past.matches
                // Dia marcado só com a carga completa e com alguém para creditar: quem entra na conta depois
                // da primeira carga ainda recebe os pontos hoje.
                if past.complete, currentUser != nil { pastMatchesDay = startedAt }
                if let user = currentUser {
                    shopState = repository.creditMatchPoints(userId: user.id, matches: past.matches, predictions: predictions)
                }
                refreshPendingVault()
            } else if fromUser {
                showBanner("Sem conexão com a ESPN: não deu para carregar os jogos anteriores")
            }
            isLoadingPastMatches = false
        }
    }

    func refreshLiveData() async {
        // Timer e "puxar para atualizar" podem coincidir: uma busca por vez, como no Android.
        guard !isRefreshingMatches else { return }
        isRefreshingMatches = true
        let previous = upcomingMatches
        async let fetchedSchedule = repository.fetchScheduleMatches(previous: previous)
        async let fetchedStandings = repository.fetchStandings()

        let schedule = await fetchedSchedule
        let standings = await fetchedStandings

        // nil = ESPN sem resposta: a lista anterior fica na tela.
        if let schedule, !schedule.isEmpty {
            matchesFetchedAt = Date()
            upcomingMatches = schedule
            let todayOnly = schedule.filter { $0.dayOffset == 0 || $0.isLiveNow }
            matches = todayOnly.isEmpty ? schedule : todayOnly
        }
        standingsByLeague.merge(standings) { _, fresh in fresh }
        liveStandingLeagues.formUnion(standings.keys)

        if let user = currentUser {
            shopState = repository.creditMatchPoints(
                userId: user.id,
                matches: upcomingMatches,
                predictions: predictions,
                goldenMatchId: goldenMatchId
            )
        }
        goldenMatchId = selectGoldenMatchId(matches: matches, todayKey: repository.currentTodayKey())
        refreshPendingVault()
        rebuildFriendsAndStats()
        schedulePreMatchNotifications()
        isRefreshingMatches = false
        loadPastMatches()
    }

    // MARK: - Predictions & Coringa 2x

    func savePrediction(matchId: String, homeScore: Int, awayScore: Int, isJoker: Bool? = nil) {
        guard let user = currentUser else { return }
        let allKnown = upcomingMatches + matches
        if let match = allKnown.first(where: { $0.id == matchId }), isPredictionLocked(match: match) {
            showBanner("Palpite travado: o jogo já começou!")
            return
        }

        var updated = predictions
        let targetDayOffset = allKnown.first(where: { $0.id == matchId })?.dayOffset ?? 0
        let finalJoker = isJoker ?? (updated[matchId]?.isJoker ?? false)
        let sameDay = allKnown.filter { $0.dayOffset == targetDayOffset }
        if finalJoker, lockedJokerOfDay(targetId: matchId, sameDay: sameDay, predictions: updated) != nil {
            showBanner("Seu Coringa de hoje já está num jogo que começou: ele não muda mais de lugar.")
            return
        }

        if finalJoker {
            // Enforce max 1 Coringa 2x per dayOffset. Só jogos conhecidos do mesmo dia, como no Android: jogo fora
            // da lista (de dias passados) contava como "hoje" e perdia o Coringa que já tinha pago.
            for (otherId, otherPred) in updated where otherId != matchId && otherPred.isJoker {
                if sameDay.contains(where: { $0.id == otherId }) {
                    updated[otherId] = Prediction(
                        matchId: otherId,
                        homeScore: otherPred.homeScore,
                        awayScore: otherPred.awayScore,
                        isJoker: false
                    )
                }
            }
        }

        updated[matchId] = Prediction(
            matchId: matchId,
            homeScore: max(0, homeScore),
            awayScore: max(0, awayScore),
            isJoker: finalJoker
        )
        predictions = updated
        repository.savePredictions(userId: user.id, predictions: updated)
        // A Cerimônia promete +5 pts no 1º palpite da semana, no saldo da loja.
        if let shop = repository.creditWeeklyStartBonus(userId: user.id) {
            shopState = shop
            showBanner("Palpite salvo • +5 pts de largada na loja")
        }

        // Sequência 🔥 (gasta Escudo de Gelo 🧊 por dia com jogo que ficou sem palpite). Dias com jogo dos últimos
        // 7 dias: os encerrados, cada um no dia em que começou. ponytail: sem os anteriores carregados (ESPN fora, ou
        // ainda chegando na abertura) e antes da janela de 7 dias, o dia não é julgado e a sequência segue; julgar
        // quando eles chegarem, se pesar.
        let todayKey = repository.currentTodayKey()
        let prevStreak = streakState
        var matchDays: [String: [String]] = [:]
        for match in pastMatches ?? [] {
            if let kickoff = match.kickoffDate {
                matchDays[repository.dayKey(for: kickoff), default: []].append(match.id)
            }
        }
        let nextStreak = updateStreakOnPrediction(
            state: prevStreak,
            todayKey: todayKey,
            matchDays: matchDays,
            predictedIds: Set(updated.keys)
        )
        if nextStreak != prevStreak {
            streakState = nextStreak
            repository.saveStreakState(userId: user.id, state: nextStreak)
            repository.recordStreakLootBoxes(userId: user.id, before: prevStreak, after: nextStreak)
        }

        rebuildFriendsAndStats()

        if !roomCode.isEmpty {
            let room = roomCode
            Task {
                if !(await pushMyBolao(room: room)) {
                    showBanner("Palpite salvo no celular, mas não chegou à sala (sem conexão). Tento de novo sozinho.")
                }
            }
        }
    }

    /// Manda meus palpites e cosméticos para a sala. A pendência é gravada ANTES do envio (se o app fechar no
    /// meio, a próxima abertura reenvia) e só sai se deu certo; o laço da sala reenvia o que ficou.
    /// Um envio por vez: o seguinte lê o estado depois de o anterior terminar, então a sala nunca recebe um
    /// retrato velho por cima de um novo, e a pendência fica com o resultado do mais novo. Igual ao Android.
    private func pushMyBolao(room: String) async -> Bool {
        let previous = bolaoPushTail
        let push = Task { () -> Bool in
            _ = await previous?.value
            guard let user = currentUser else { return false }
            repository.roomPushPending = true
            let ok = await repository.pushUserBolaoToRoom(
                roomCode: room,
                user: user,
                predictions: predictions,
                shopState: shopState,
                weeklyPoints: weeklyPoints // ranking semanal (main): o reenvio não pode zerar
            )
            repository.roomPushPending = !ok
            return ok
        }
        bolaoPushTail = push
        return await push.value
    }

    func toggleJoker(matchId: String) {
        let allKnown = upcomingMatches + matches
        guard let match = allKnown.first(where: { $0.id == matchId }), !isPredictionLocked(match: match) else {
            showBanner("Palpite travado: o jogo já começou!")
            return
        }
        let existing = predictions[matchId]
        let nextJoker = !(existing?.isJoker ?? false)
        savePrediction(
            matchId: matchId,
            homeScore: existing?.homeScore ?? 0,
            awayScore: existing?.awayScore ?? 0,
            isJoker: nextJoker
        )
        guard predictions[matchId]?.isJoker == nextJoker else { return } // recusado: o aviso já saiu
        showBanner(nextJoker ? "Coringa 2x ativado neste jogo!" : "Coringa 2x removido.")
    }

    // MARK: - Shop & Daily Challenges

    func purchaseShopItem(_ item: ShopItem) {
        guard let user = currentUser else { return }
        switch repository.purchaseShopItem(userId: user.id, item: item) {
        case .success(let newState):
            shopState = newState
            if item.id == "powerup_ice_shield" {
                streakState = repository.loadStreakState(userId: user.id)
                showBanner("🧊 Escudo de Gelo adquirido! (\(streakState.iceShields)x)")
            } else {
                showBanner("\(item.name) desbloqueado!")
            }
            rebuildFriendsAndStats()
            if !roomCode.isEmpty {
                Task { await syncRoom() }
            }
        case .failure(let err):
            showBanner(err.localizedDescription)
        }
    }

    // MARK: - Live Reactions, Mystery Loot Box & Weekly Ceremony

    func sendLiveReaction(_ emoji: String) {
        let sender = currentUser?.name ?? "Você"
        let event = LiveReactionEvent(
            id: Int64(Date().timeIntervalSince1970 * 1000) ^ Int64.random(in: 1...9999),
            emoji: emoji,
            senderName: sender
        )
        liveReactions = (liveReactions + [event]).suffix(8).map { $0 }
        sendQuickReaction("\(emoji) Reação ao vivo!")
        Task {
            try? await Task.sleep(nanoseconds: 3_000_000_000)
            dismissLiveReaction(event.id)
        }
    }

    func dismissLiveReaction(_ id: Int64) {
        liveReactions.removeAll { $0.id == id }
    }

    @discardableResult
    func openMysteryLootBox() -> LootBoxReward? {
        guard let user = currentUser, pendingLootBoxes > 0 else { return nil }
        let lockedLootItems = ShopCatalog.items.filter {
            $0.isLootOnly && !shopState.ownedItemIds.contains($0.id)
        }
        let reward: LootBoxReward
        if let rareItem = lockedLootItems.randomElement(), Int.random(in: 0...99) < 45 {
            shopState = repository.unlockLootReward(userId: user.id, item: rareItem, bonusPoints: 10)
            reward = LootBoxReward(
                title: "Item Mítico Desbloqueado!",
                description: "Você ganhou \(rareItem.name) + 10 pts bônus!",
                bonusPoints: 10,
                unlockedItem: rareItem
            )
        } else {
            let bonus = [15, 25, 35, 50].randomElement() ?? 20
            shopState = repository.unlockLootReward(userId: user.id, item: nil, bonusPoints: bonus)
            reward = LootBoxReward(
                title: "Baú de Pontos!",
                description: "+\(bonus) pontos creditados na sua Loja.",
                bonusPoints: bonus,
                unlockedItem: nil
            )
        }
        repository.incrementLootBoxesOpened(userId: user.id)
        lastLootReward = reward
        rebuildFriendsAndStats()
        return reward
    }

    func dismissLootReward() {
        lastLootReward = nil
    }

    func dismissWeeklyCeremony() {
        if let lw = lastWeekResult {
            repository.saveLastCeremonyWeekLabel(lw.weekLabel)
        }
        showWeeklyCeremony = false
    }

    func equipShopItem(_ item: ShopItem) {
        guard let user = currentUser else { return }
        shopState = repository.equipShopItem(userId: user.id, item: item)
        rebuildFriendsAndStats()
        showBanner("\(item.name) equipado!")
        if !roomCode.isEmpty {
            Task { await syncRoom() }
        }
    }

    func claimDailyChallenge(_ challengeId: String) {
        guard let user = currentUser,
              let challenge = dailyChallenges.first(where: { $0.id == challengeId }),
              challenge.isCompleted, !challenge.claimed else {
            return
        }
        shopState = repository.markChallengeClaimed(
            userId: user.id,
            challengeId: challengeId,
            rewardPoints: challenge.rewardPoints
        )
        rebuildFriendsAndStats()
        showBanner("+\(challenge.rewardPoints) pts resgatados!")
    }

    // MARK: - Room Sync & Optional PIN

    func updateRoomPin(_ rawPin: String) {
        roomPin = repository.saveRoomPin(rawPin)
    }

    func joinOrCreateRoom(_ rawCode: String, pin: String? = nil) {
        if let pin = pin {
            roomPin = repository.saveRoomPin(pin)
        }
        let clean = repository.saveRoomCode(rawCode)
        // Trocar de sala deixa para trás o que não chegou à antiga; tocar "Entrar" de novo na mesma sala (o
        // campo já vem com o código dela) não apaga nada.
        if clean != roomCode { clearChatOutbox() }
        roomCode = clean
        chatMessages = mergeChatOutbox(
            repository.loadLocalChat(roomCode: clean, currentUserId: currentUser?.id),
            Array(chatOutbox.values)
        ).messages
        if clean.isEmpty {
            repository.roomPushPending = false
            syncStatusText = nil
            rebuildFriendsAndStats()
            return
        }
        Task { await syncRoom() }
    }

    func createNewRoom() {
        joinOrCreateRoom(repository.generateRoomCode())
    }

    func leaveRoom() {
        _ = repository.saveRoomCode("")
        roomCode = ""
        clearChatOutbox()
        repository.roomPushPending = false
        syncStatusText = nil
        chatMessages = repository.loadLocalChat(roomCode: "", currentUserId: currentUser?.id)
        rebuildFriendsAndStats()
    }

    /// O app voltou para a frente: placares e sala na hora, sem esperar o próximo ciclo do laço.
    func appBecameActive() {
        guard currentUser != nil else { return }
        Task {
            await refreshLiveData()
            await refreshRoomParticipants()
        }
    }

    /// Atualiza só a lista da sala. Se o usuário trocar ou sair da sala durante a busca,
    /// a resposta da sala antiga é descartada (o Android faz o mesmo em syncRoomNow).
    private func refreshRoomParticipants() async {
        let room = roomCode
        if !room.isEmpty, repository.roomPushPending { _ = await pushMyBolao(room: room) }
        guard !room.isEmpty,
              let fetched = await repository.fetchRoomParticipants(roomCode: room, currentUserId: currentUser?.id),
              room == roomCode else { return }
        friends = mergeFriendsWithCurrentUser(fetched)
        syncStatusText = "Sala \(room) sincronizada (\(friends.count) participantes)"
    }

    func syncRoom() async {
        guard !roomCode.isEmpty else {
            rebuildFriendsAndStats()
            return
        }
        isSyncingRoom = true
        _ = await pushMyBolao(room: roomCode)
        if let fetchedFriends = await repository.fetchRoomParticipants(roomCode: roomCode, currentUserId: currentUser?.id) {
            friends = mergeFriendsWithCurrentUser(fetchedFriends)
            syncStatusText = "Sala \(roomCode) sincronizada (\(friends.count) participantes)"
        } else {
            syncStatusText = "Sem conexão ou PIN inválido — exibindo dados locais"
            rebuildFriendsAndStats()
        }
        await refreshChat()
        isSyncingRoom = false
    }

    private func mergeFriendsWithCurrentUser(_ remote: [FriendBolao]) -> [FriendBolao] {
        var result = remote
        let weekId = repository.currentIsoWeekId()
        if let user = currentUser {
            let localThumb = repository.encodeAvatarThumbnailBase64(photoPath: user.avatarImagePath)
            if let idx = result.firstIndex(where: { $0.id == user.id }) {
                let existing = result[idx]
                result[idx] = FriendBolao(
                    id: existing.id,
                    name: "\(user.name) (Você)",
                    subtitle: existing.subtitle,
                    avatarColorHex: user.avatarColorHex,
                    predictions: predictions,
                    isCurrentUser: true,
                    avatarImagePath: user.avatarImagePath,
                    avatarPhotoBase64: existing.avatarPhotoBase64 ?? localThumb,
                    equippedFrameId: shopState.equippedFrameId,
                    equippedTitle: ShopCatalog.findById(shopState.equippedTitleId)?.badgeText,
                    weeklyPoints: max(existing.weeklyPoints, weeklyPoints),
                    weekId: weekId
                )
            } else {
                result.append(
                    FriendBolao(
                        id: user.id,
                        name: "\(user.name) (Você)",
                        subtitle: "Sala \(roomCode) • \(user.favoriteLeague.shortName)",
                        avatarColorHex: user.avatarColorHex,
                        predictions: predictions,
                        isCurrentUser: true,
                        avatarImagePath: user.avatarImagePath,
                        avatarPhotoBase64: localThumb,
                        equippedFrameId: shopState.equippedFrameId,
                        equippedTitle: ShopCatalog.findById(shopState.equippedTitleId)?.badgeText,
                        weeklyPoints: weeklyPoints,
                        weekId: weekId
                    )
                )
            }
        }
        return result
    }

    // MARK: - Chat

    /// Contador, não Bool: ao trocar o tema a tela do chat é recriada, e o onAppear da nova pode vir antes
    /// do onDisappear da velha (com Bool, o polling parava com o chat aberto).
    private var chatScreensVisible = 0

    func setChatScreenVisible(_ visible: Bool) {
        chatScreensVisible = max(0, chatScreensVisible + (visible ? 1 : -1))
        guard chatScreensVisible > 0 else {
            chatPollingTask?.cancel()
            chatPollingTask = nil
            return
        }
        guard chatPollingTask == nil else { return }
        chatPollingTask = Task {
            while !Task.isCancelled {
                await refreshChat()
                try? await Task.sleep(nanoseconds: 5_000_000_000)
            }
        }
    }

    func refreshChat() async {
        let room = roomCode
        guard !room.isEmpty else { return }
        chatFetchStarted += 1
        let gen = chatFetchStarted
        // Resposta velha (uma busca começada depois já foi aplicada) não some com a mensagem que acabou de
        // chegar; resposta da sala anterior também não entra.
        guard let remote = await repository.fetchRoomChat(roomCode: room, currentUserId: currentUser?.id),
              gen > chatFetchApplied, room == roomCode else { return }
        chatFetchApplied = gen
        repository.saveLocalChat(roomCode: room, messages: remote)
        let merged = mergeChatOutbox(remote, Array(chatOutbox.values))
        for id in merged.arrived { chatOutbox[id] = nil }
        chatFailedIds.subtract(merged.arrived)
        chatMessages = merged.messages
    }

    /// O que não chegou à sala antiga fica para trás ao trocar de sala.
    private func clearChatOutbox() {
        chatOutbox = [:]
        chatFailedIds = []
    }

    func sendChatMessage(_ rawText: String) {
        let trimmed = rawText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let user = currentUser else { return }

        let titleBadge = ShopCatalog.findById(shopState.equippedTitleId)?.badgeText
        let flairBadge = ShopCatalog.findById(shopState.equippedFlairId)?.id
        let msg = ChatMessage(
            id: "\(Int64(Date().timeIntervalSince1970 * 1000))-\(UUID().uuidString.prefix(6))",
            senderId: user.id,
            senderName: user.name,
            senderAvatarColorHex: user.avatarColorHex,
            senderTitle: titleBadge,
            senderFlair: flairBadge,
            text: String(trimmed.prefix(500)),
            timestampMillis: Int64(Date().timeIntervalSince1970 * 1000),
            isCurrentUser: true
        )

        var next = chatMessages
        next.append(msg)
        if next.count > 100 { next = Array(next.suffix(100)) }
        chatMessages = next
        // Na sala, a cópia local só guarda o que o servidor confirmou (chega pelo refreshChat).
        if roomCode.isEmpty { repository.saveLocalChat(roomCode: roomCode, messages: next) }
        repository.markChatSentToday(userId: user.id)
        rebuildFriendsAndStats()

        if !roomCode.isEmpty {
            chatOutbox[msg.id] = msg
            deliverChat(msg, room: roomCode)
        }
    }

    /// Manda uma mensagem do outbox. Se falhar, ela fica na conversa marcada "não enviada" e o toque reenvia
    /// com o mesmo id: se a primeira tiver chegado sem resposta, o id repetido vira uma mensagem só.
    private func deliverChat(_ msg: ChatMessage, room: String) {
        chatFailedIds.remove(msg.id)
        isSendingChat = true
        Task {
            let ok = await repository.pushRoomChatMessage(roomCode: room, message: msg)
            isSendingChat = false
            // Sai do outbox quando aparecer na lista do servidor (refreshChat), não pelo "ok" do POST. Falha só
            // marca o que ainda está no outbox: trocou de sala, ou o servidor já mostrou a mensagem, não marca.
            if ok {
                await refreshChat()
            } else if room == roomCode, chatOutbox[msg.id] != nil {
                chatFailedIds.insert(msg.id)
                showBanner("Mensagem não enviada: sem conexão com a sala. Toque nela para reenviar.")
            }
        }
    }

    func retryChatMessage(id: String) {
        guard chatFailedIds.contains(id), let msg = chatOutbox[id] else { return } // sem falha = já está indo
        deliverChat(msg, room: roomCode)
    }

    func sendQuickReaction(_ reactionText: String) {
        sendChatMessage(reactionText)
    }

    // MARK: - Stats, Weekly Ranking & Challenges

    func totalPoints(for participantPredictions: [String: Prediction]) -> Int {
        let allMatches = Dictionary(grouping: upcomingMatches + matches, by: \.id).compactMapValues(\.first).values
        return allMatches.reduce(0) { sum, match in
            let pts = calculatePredictionPoints(match: match, prediction: participantPredictions[match.id])
            let goldenBonus = (match.id == goldenMatchId && pts > 0) ? 5 : 0
            return sum + pts + goldenBonus
        }
    }

    func rankingPoints(for friend: FriendBolao) -> Int {
        let todayPts = totalPoints(for: friend.predictions)
        if friend.isCurrentUser {
            return max(weeklyPoints, todayPts)
        }
        return max(friend.weeklyPoints, todayPts)
    }

    func oracle(for match: Match) -> MatchOracle {
        let table = standingsByLeague[match.league] ?? []
        return computeMatchOracle(match: match, standings: table)
    }

    private func rebuildFriendsAndStats() {
        let allMatches = Array(Dictionary(grouping: upcomingMatches + matches, by: \.id).compactMapValues(\.first).values)
        currentWeekLabel = repository.currentWeekLabel()

        if let user = currentUser {
            let result = repository.recordWeeklyPointsAndCheckRollover(
                user: user,
                matches: allMatches,
                predictions: predictions,
                participants: friends,
                shopState: shopState
            )
            weeklyPoints = result.weeklyPoints
            lastWeekResult = result.lastWeekResult
        }

        if roomCode.isEmpty {
            friends = repository.buildLocalRealParticipants(
                currentUser: currentUser,
                currentPredictions: predictions,
                shopState: shopState,
                weeklyPoints: weeklyPoints
            )
        } else {
            friends = mergeFriendsWithCurrentUser(friends)
        }

        // Mesma conta do Android (computeUserStats): lista na ordem do calendário, pontos sem o
        // dobro do Coringa, e sequência atual contada do jogo mais recente para trás.
        var seenIds = Set<String>()
        let evaluatedMatches = (upcomingMatches.isEmpty ? matches : upcomingMatches)
            .filter { seenIds.insert($0.id).inserted }
            .filter { $0.status != .scheduled && predictions[$0.id] != nil }
        let evaluated = evaluatedMatches.count
        var exact = 0
        var outcome = 0
        var streak = 0
        var streakBroken = false

        for match in evaluatedMatches.reversed() {
            let pred = predictions[match.id]
            let pts = calculatePredictionPoints(match: match, prediction: pred)
            let basePts = pred?.isJoker == true ? pts / 2 : pts
            if basePts == 10 { exact += 1 }
            if basePts >= 5 {
                outcome += 1
                if !streakBroken { streak += 1 }
            } else {
                streakBroken = true
            }
        }

        let accuracy = evaluated > 0 ? Int((Double(outcome) / Double(evaluated)) * 100.0) : 0
        userStats = UserStats(
            exactHits: exact,
            outcomeHits: outcome,
            totalEvaluated: evaluated,
            currentStreak: streak,
            accuracyPercent: accuracy
        )

        // Compute Rank Deltas (▲ +N / ▼ -N) & trigger overtake banner
        let sortedByRank = friends.sorted { rankingPoints(for: $0) > rankingPoints(for: $1) }
        var newRanks: [String: Int] = [:]
        var newDeltas: [String: Int] = [:]
        for (idx, friend) in sortedByRank.enumerated() {
            let rank = idx + 1
            newRanks[friend.id] = rank
            if let prev = previousRanks[friend.id] {
                newDeltas[friend.id] = prev - rank
                if friend.isCurrentUser && prev - rank > 0 {
                    showBanner("🚀 Gol! Você passou e assumiu o #\(rank)!")
                }
            }
        }
        if !newRanks.isEmpty {
            previousRanks = newRanks
            rankDeltas = newDeltas
        }

        if let user = currentUser {
            let opened = repository.loadLootBoxesOpened(userId: user.id)
            let earnedBoxes = (exact / 3)
                + repository.streakLootBoxesEarned(userId: user.id, currentStreak: streakState.currentStreak)
            pendingLootBoxes = max(0, earnedBoxes - opened)
            if let lw = lastWeekResult, repository.loadLastCeremonyWeekLabel() != lw.weekLabel {
                showWeeklyCeremony = true
            }
        } else {
            pendingLootBoxes = 0
        }

        if let user = currentUser {
            let claimed = repository.loadClaimedChallenges(userId: user.id)
            // Desafio é diário: só conta jogo de hoje. Lista buscada ontem (app retomado depois da
            // meia-noite) não conta até a próxima busca, senão os desafios de ontem pagariam de novo.
            let fetchedToday = matchesFetchedAt.map { Calendar.current.isDateInToday($0) } ?? false
            let todayMatches = fetchedToday ? matches.filter { $0.dayOffset == 0 } : []
            let todayIds = Set(todayMatches.map(\.id))
            let todayPredCount = predictions.keys.filter { todayIds.contains($0) }.count
            let sentChatToday = repository.hasSentChatToday(userId: user.id)
            let hitCount = todayMatches.filter {
                $0.status == .finished && calculatePredictionPoints(match: $0, prediction: predictions[$0.id]) >= 5
            }.count

            dailyChallenges = [
                DailyChallenge(
                    id: "daily_predict_3",
                    title: "Palpite em 3 jogos hoje",
                    description: "Salve palpites em 3 partidas da rodada de hoje.",
                    rewardPoints: 10,
                    progress: min(3, todayPredCount),
                    target: 3,
                    claimed: claimed.contains("daily_predict_3")
                ),
                DailyChallenge(
                    id: "daily_chat_1",
                    title: "Mande uma mensagem no chat",
                    description: "Participe da resenha da sala no bate-papo.",
                    rewardPoints: 5,
                    progress: sentChatToday ? 1 : 0,
                    target: 1,
                    claimed: claimed.contains("daily_chat_1")
                ),
                DailyChallenge(
                    id: "daily_hit_1",
                    title: "Acerte 1 resultado ou cravada",
                    description: "Pontue em pelo menos uma partida encerrada hoje.",
                    rewardPoints: 15,
                    progress: min(1, hitCount),
                    target: 1,
                    claimed: claimed.contains("daily_hit_1")
                )
            ]
        } else {
            dailyChallenges = []
        }
    }
}
