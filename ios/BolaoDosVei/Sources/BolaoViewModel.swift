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
    @Published var selectedTheme: ClubThemePreset = .obsidian
    @Published var notificationSettings: NotificationSettings = NotificationSettings()

    // Matches & Standings
    @Published var matches: [Match] = []
    @Published var upcomingMatches: [Match] = []
    @Published var standingsByLeague: [League: [StandingRow]] = [:]
    @Published var selectedLeague: League? = nil
    @Published var selectedStandingsLeague: League = .brasileirao
    @Published var selectedDayFilter: MatchDayFilter = .today
    @Published var isRefreshingMatches: Bool = false

    // Predictions, Weekly Cycle & Stats
    @Published var predictions: [String: Prediction] = [:]
    @Published var userStats: UserStats = UserStats()
    @Published var weeklyPoints: Int = 0
    @Published var currentWeekLabel: String = ""
    @Published var lastWeekResult: LastWeekResult?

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
    private var chatPollingTask: Task<Void, Never>?

    // Feedback Banner
    @Published var bannerMessage: String?
    private var bannerDismissTask: Task<Void, Never>?

    init() {
        bootstrap()
    }

    private func bootstrap() {
        let user = repository.getCurrentUser()
        let savedRoom = repository.loadRoomCode()
        currentUser = user
        roomCode = savedRoom
        roomPin = repository.loadRoomPin()
        selectedTheme = repository.loadSelectedTheme()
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
        }
        chatMessages = repository.loadLocalChat(roomCode: savedRoom, currentUserId: user?.id)
        rebuildFriendsAndStats()

        Task {
            await refreshLiveData()
            if !savedRoom.isEmpty {
                await syncRoom()
            }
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

    func selectTheme(_ theme: ClubThemePreset) {
        selectedTheme = theme
        repository.saveSelectedTheme(theme)
        showBanner("Tema \(theme.displayName) aplicado!")
    }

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
        case .failure(let err):
            authError = err.localizedDescription
        }
    }

    func logout() {
        chatPollingTask?.cancel()
        repository.logout()
        currentUser = nil
        predictions = [:]
        shopState = UserShopState()
        friends = []
        weeklyPoints = 0
        authError = nil
    }

    func updateProfile(name: String, colorHex: UInt64, favoriteLeague: League) {
        guard let user = currentUser else { return }
        switch repository.updateUserProfile(
            userId: user.id,
            newName: name,
            newColorHex: colorHex,
            newFavoriteLeague: favoriteLeague
        ) {
        case .success(let updated):
            currentUser = updated
            rebuildFriendsAndStats()
            showBanner("Perfil atualizado!")
            Task { await syncRoom() }
        case .failure(let err):
            showBanner(err.localizedDescription)
        }
    }

    func saveAvatarPhoto(data: Data) {
        guard let user = currentUser else { return }
        guard let path = repository.saveProfilePhotoData(userId: user.id, imageData: data),
              let updated = repository.updateUserAvatarPhoto(userId: user.id, photoPath: path) else {
            showBanner("Não foi possível salvar a foto.")
            return
        }
        currentUser = updated
        rebuildFriendsAndStats()
        showBanner("Foto de perfil atualizada!")
        if !roomCode.isEmpty {
            Task { await syncRoom() }
        }
    }

    // MARK: - Live Matches & Standings

    func refreshLiveData() async {
        isRefreshingMatches = true
        async let fetchedSchedule = repository.fetchScheduleMatches()
        async let fetchedStandings = repository.fetchStandings()

        let schedule = await fetchedSchedule
        let standings = await fetchedStandings

        if !schedule.isEmpty {
            upcomingMatches = schedule
            let todayOnly = schedule.filter { $0.dayOffset == 0 || $0.isLiveNow }
            matches = todayOnly.isEmpty ? schedule : todayOnly
        }
        if !standings.isEmpty {
            standingsByLeague = standings
        }

        if let user = currentUser {
            shopState = repository.creditMatchPoints(userId: user.id, matches: upcomingMatches, predictions: predictions)
        }
        rebuildFriendsAndStats()
        schedulePreMatchNotifications()
        isRefreshingMatches = false
    }

    // MARK: - Predictions & Coringa 2x

    func savePrediction(matchId: String, homeScore: Int, awayScore: Int, isJoker: Bool? = nil) {
        guard let user = currentUser else { return }
        let allKnown = upcomingMatches + matches
        if let match = allKnown.first(where: { $0.id == matchId }), match.status != .scheduled {
            showBanner("Palpite travado: o jogo já começou!")
            return
        }

        var updated = predictions
        let targetDayOffset = allKnown.first(where: { $0.id == matchId })?.dayOffset ?? 0
        let finalJoker = isJoker ?? (updated[matchId]?.isJoker ?? false)

        if finalJoker {
            for (otherId, otherPred) in updated where otherId != matchId && otherPred.isJoker {
                let otherDay = allKnown.first(where: { $0.id == otherId })?.dayOffset ?? 0
                if otherDay == targetDayOffset {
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
        rebuildFriendsAndStats()

        if !roomCode.isEmpty {
            let currentWeekly = weeklyPoints
            Task {
                _ = await repository.pushUserBolaoToRoom(
                    roomCode: roomCode,
                    user: user,
                    predictions: updated,
                    shopState: shopState,
                    weeklyPoints: currentWeekly
                )
            }
        }
    }

    func toggleJoker(matchId: String) {
        let allKnown = upcomingMatches + matches
        guard let match = allKnown.first(where: { $0.id == matchId }), match.status == .scheduled else {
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
        showBanner(nextJoker ? "Coringa 2x ativado neste jogo!" : "Coringa 2x removido.")
    }

    // MARK: - Shop & Daily Challenges

    func purchaseShopItem(_ item: ShopItem) {
        guard let user = currentUser else { return }
        switch repository.purchaseShopItem(userId: user.id, item: item) {
        case .success(let newState):
            shopState = newState
            rebuildFriendsAndStats()
            showBanner("\(item.name) desbloqueado!")
            if !roomCode.isEmpty {
                Task { await syncRoom() }
            }
        case .failure(let err):
            showBanner(err.localizedDescription)
        }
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
        roomCode = clean
        chatMessages = repository.loadLocalChat(roomCode: clean, currentUserId: currentUser?.id)
        if clean.isEmpty {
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
        syncStatusText = nil
        chatMessages = repository.loadLocalChat(roomCode: "", currentUserId: currentUser?.id)
        rebuildFriendsAndStats()
    }

    func syncRoom() async {
        guard !roomCode.isEmpty else {
            rebuildFriendsAndStats()
            return
        }
        isSyncingRoom = true
        if let user = currentUser {
            _ = await repository.pushUserBolaoToRoom(
                roomCode: roomCode,
                user: user,
                predictions: predictions,
                shopState: shopState,
                weeklyPoints: weeklyPoints
            )
        }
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

    func setChatScreenVisible(_ visible: Bool) {
        chatPollingTask?.cancel()
        chatPollingTask = nil
        guard visible else { return }
        chatPollingTask = Task {
            while !Task.isCancelled {
                await refreshChat()
                try? await Task.sleep(nanoseconds: 5_000_000_000)
            }
        }
    }

    func refreshChat() async {
        guard !roomCode.isEmpty else { return }
        if let remote = await repository.fetchRoomChat(roomCode: roomCode, currentUserId: currentUser?.id) {
            chatMessages = remote
            repository.saveLocalChat(roomCode: roomCode, messages: remote)
        }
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
        repository.saveLocalChat(roomCode: roomCode, messages: next)
        rebuildFriendsAndStats()

        if !roomCode.isEmpty {
            isSendingChat = true
            Task {
                _ = await repository.pushRoomChatMessage(roomCode: roomCode, message: msg)
                isSendingChat = false
            }
        }
    }

    func sendQuickReaction(_ reactionText: String) {
        sendChatMessage(reactionText)
    }

    // MARK: - Stats, Weekly Ranking & Challenges

    func totalPoints(for participantPredictions: [String: Prediction]) -> Int {
        let allMatches = Dictionary(grouping: upcomingMatches + matches, by: \.id).compactMapValues(\.first).values
        return allMatches.reduce(0) { sum, match in
            sum + calculatePredictionPoints(match: match, prediction: participantPredictions[match.id])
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

        var exact = 0
        var outcome = 0
        var evaluated = 0
        var streak = 0
        var maxStreak = 0

        for match in allMatches where match.status != .scheduled {
            guard let pred = predictions[match.id] else { continue }
            evaluated += 1
            let pts = calculatePredictionPoints(match: match, prediction: pred)
            if pts >= 10 {
                exact += 1
                outcome += 1
                streak += 1
                maxStreak = max(maxStreak, streak)
            } else if pts > 0 {
                outcome += 1
                streak += 1
                maxStreak = max(maxStreak, streak)
            } else {
                streak = 0
            }
        }

        let accuracy = evaluated > 0 ? Int((Double(outcome) / Double(evaluated)) * 100.0) : 0
        userStats = UserStats(
            exactHits: exact,
            outcomeHits: outcome,
            totalEvaluated: evaluated,
            currentStreak: maxStreak,
            accuracyPercent: accuracy
        )

        if let user = currentUser {
            let claimed = repository.loadClaimedChallenges(userId: user.id)
            let todayIds = Set(matches.map(\.id))
            let todayPredCount = predictions.keys.filter { todayIds.contains($0) }.count
            let sentChatCount = chatMessages.filter(\.isCurrentUser).count
            let hitCount = outcome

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
                    progress: min(1, sentChatCount),
                    target: 1,
                    claimed: claimed.contains("daily_chat_1")
                ),
                DailyChallenge(
                    id: "daily_hit_1",
                    title: "Acerte 1 resultado ou cravada",
                    description: "Pontue em pelo menos uma partida encerrada/ao vivo.",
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
