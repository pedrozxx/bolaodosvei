package com.bolaodosvei.app

import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.bolaodosvei.app.ui.components.ClubBandScroll
import com.bolaodosvei.app.ui.components.ThemeRevealHost
import com.bolaodosvei.app.ui.components.TeamCrest
import com.bolaodosvei.app.ui.components.ClubBand
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bolaodosvei.app.model.League
import com.bolaodosvei.app.model.MatchStatus
import com.bolaodosvei.app.model.ShopCatalog
import com.bolaodosvei.app.ui.components.BolaoLogoBadge
import com.bolaodosvei.app.ui.components.ClubThemeBackdrop
import com.bolaodosvei.app.ui.components.FloatingLiveReactionsOverlay
import com.bolaodosvei.app.ui.components.GoalAnimationOverlay
import com.bolaodosvei.app.ui.components.LiveTickerBar
import com.bolaodosvei.app.ui.components.MysteryLootBoxDialog
import com.bolaodosvei.app.ui.components.RoundVaultRevealDialog
import com.bolaodosvei.app.ui.components.SplashIntroOverlay
import com.bolaodosvei.app.ui.components.UpdateAvailableDialog
import com.bolaodosvei.app.ui.components.WeeklyCeremonyDialog
import com.bolaodosvei.app.ui.screens.*
import com.bolaodosvei.app.ui.theme.*
import com.bolaodosvei.app.viewmodel.BolaoViewModel

private enum class MainTab(val label: String, val icon: ImageVector) {
    BOLAO("Bolão", Icons.Default.SportsSoccer),
    TABELAS("Tabelas", Icons.Default.EmojiEvents),
    CHAT("Chat", Icons.AutoMirrored.Filled.Chat),
    LOJA("Loja", Icons.Default.ShoppingBag),
    PERFIL("Grupo", Icons.Default.Groups)
}

private enum class GroupSubTab(val label: String) {
    AMIGOS("Amigos & Sala"),
    PERFIL("Meu Perfil")
}

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully by MatchNotificationManager */ }

    // Mesma instância que o viewModel() do Compose usa (mesmo dono e mesma chave).
    private val bolaoViewModel: BolaoViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        bolaoViewModel.onAppVisibilityChanged(foreground = true)
    }

    override fun onStop() {
        // Girar a tela recria a Activity (onStop/onStart), mas o app não saiu: não conta como segundo plano.
        if (!isChangingConfigurations) bolaoViewModel.onAppVisibilityChanged(foreground = false)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            BolaoAppRoot()
        }
    }
}

@Composable
private fun BolaoAppRoot(viewModel: BolaoViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val activeTheme = remember(state.selectedThemeId) {
        ClubThemesCatalog.findById(state.selectedThemeId)
    }

    var showSplashIntro by rememberSaveable { mutableStateOf(true) }
    // Ícones escuros nas barras só sobre o fundo claro do tema: splash, login e gol são escuros em qualquer tema
    val lightBars = activeTheme.isLightTheme && state.currentUser != null && !showSplashIntro && state.activeGoalEvent == null

    BolaoDosVeiTheme(themePreset = activeTheme, lightSystemBars = lightBars) {
        var currentTab by rememberSaveable { mutableStateOf(MainTab.BOLAO) }
        val pagerState = rememberPagerState(initialPage = currentTab.ordinal) { MainTab.entries.size }
        val coroutineScope = rememberCoroutineScope()
        var groupSubTab by rememberSaveable { mutableStateOf(GroupSubTab.AMIGOS) }
        var showSettings by rememberSaveable { mutableStateOf(false) }
        var showLootDialog by rememberSaveable { mutableStateOf(false) }
        // Rolagem de cada aba, para a faixa do clube acompanhar a da aba aberta (o pager guarda a posição de cada uma).
        // Recriada ao voltar de Configurações, que descarta as listas; a sub-aba do Grupo começa do topo.
        val bandScrolls = remember(showSettings) { List(MainTab.entries.size) { ClubBandScroll() } }
        LaunchedEffect(groupSubTab) { bandScrolls[MainTab.PERFIL.ordinal].offset = 0f }
        var bolaoLeagueFilter by rememberSaveable { mutableStateOf<League?>(null) }
        val equippedFrameAccentHex = remember(state.shopState.equippedFrameId) {
            ShopCatalog.findById(state.shopState.equippedFrameId)?.accentHex
        }

        val user = state.currentUser

        // A troca de tema nasce do toque: revelação circular a partir do cartão escolhido (ThemeReveal.kt)
        ThemeRevealHost { changeTheme ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (user == null) {
                LoginScreen(
                    savedAccounts = state.savedAccounts,
                    onLogin = { email, pass -> viewModel.login(email, pass) },
                    onRegister = { name, email, pass, colorHex, league ->
                        viewModel.register(name, email, pass, colorHex, league)
                    },
                    onResetPassword = { email, name, newPass ->
                        viewModel.resetPassword(email, name, newPass)
                    }
                )
            } else if (showSettings) {
                SettingsScreen(
                    user = user,
                    selectedThemeId = state.selectedThemeId,
                    equippedFrameAccentHex = equippedFrameAccentHex,
                    onSelectTheme = { preset -> changeTheme { viewModel.selectTheme(preset.id, preset.name) } },
                    onUpdateProfile = { name, colorHex, league ->
                        viewModel.updateProfile(name, colorHex, league)
                    },
                    onUpdateProfilePhoto = { uri -> viewModel.updateProfilePhoto(uri) },
                    onRemoveProfilePhoto = { viewModel.removeProfilePhoto() },
                    onBack = { showSettings = false }
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize()
                ) {
                    LaunchedEffect(pagerState.currentPage) {
                        val targetTab = MainTab.entries.getOrNull(pagerState.currentPage)
                        if (targetTab != null && targetTab != currentTab) {
                            currentTab = targetTab
                        }
                    }
                    LaunchedEffect(currentTab) {
                        viewModel.setChatScreenVisible(currentTab == MainTab.CHAT)
                        if (pagerState.currentPage != currentTab.ordinal) {
                            pagerState.scrollToPage(currentTab.ordinal)
                        }
                    }
            // Fundo calmo: só o degradê do clube. O padrão e o escudo ficam na faixa do topo (ClubBand).
            Box(modifier = Modifier.fillMaxSize().background(activeTheme.backgroundBrush))

            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    Box {
                    ClubBand(theme = activeTheme, modifier = Modifier.matchParentSize(), scrollPx = { bandScrolls[pagerState.currentPage].offset })
                    Column(modifier = Modifier.statusBarsPadding()) {
                        // Cabeçalho sobre a faixa do clube (sem fundo próprio: o clube aparece aqui, sempre visível)
                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (activeTheme.logoUrl.isNotBlank()) {
                                        TeamCrest(
                                            teamName = activeTheme.name,
                                            shortName = activeTheme.name.take(3),
                                            logoUrl = activeTheme.logoUrl,
                                            colorHex = activeTheme.accentHex,
                                            size = 36.dp
                                        )
                                    } else {
                                        BolaoLogoBadge(size = 36.dp)
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Bolão dos Véi",
                                            color = activeTheme.textPrimaryColor,
                                            fontFamily = BolaoDisplayFontFamily,
                                            fontSize = 18.sp,
                                            letterSpacing = (-0.5).sp
                                        )
                                        Text(
                                            text = if (activeTheme.league != null) "${user.name} • ${activeTheme.name}" else user.name,
                                            color = activeTheme.textSecondaryColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val streak = state.streakState.currentStreak
                                    val shields = state.streakState.iceShields
                                    Surface(
                                        color = activeTheme.cardColor,
                                        border = BorderStroke(1.dp, activeTheme.borderColor),
                                        shape = CircleShape,
                                        modifier = Modifier.clearAndSetSemantics {
                                            contentDescription = "Sequência de $streak ${if (streak == 1) "dia" else "dias"}, " +
                                                "$shields ${if (shields == 1) "escudo de gelo" else "escudos de gelo"}"
                                        }
                                    ) {
                                        Text(
                                            text = "🔥$streak • 🧊$shields",
                                            color = activeTheme.textPrimaryColor,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                    if (state.pendingLootBoxes > 0) {
                                        Surface(
                                            color = GoldAccent.copy(alpha = 0.2f),
                                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .semantics { contentDescription = "Caixa misteriosa: ${state.pendingLootBoxes} para abrir" }
                                                .clickable(role = Role.Button) { showLootDialog = true }
                                        ) {
                                            Text(
                                                text = "🎁 ${state.pendingLootBoxes}",
                                                color = GoldAccent,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                                    .clearAndSetSemantics { }
                                            )
                                        }
                                    }
                                    Surface(
                                        color = activeTheme.cardColor,
                                        border = BorderStroke(1.dp, activeTheme.borderColor),
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "${state.shopState.availablePoints} pts",
                                            color = activeTheme.textPrimaryColor,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = activeTheme.cardColor,
                                        border = BorderStroke(1.dp, activeTheme.borderColor),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        IconButton(
                                            onClick = { showSettings = true },
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = "Configurações e Temas",
                                                tint = activeTheme.textPrimaryColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Top Live Bar showing ALL games happening today in real time
                        LiveTickerBar(
                            matches = state.matches,
                            lastUpdated = state.lastUpdated,
                            isRefreshing = state.isRefreshing,
                            onRefresh = { viewModel.refreshLiveData() },
                            onMatchClick = { match ->
                                viewModel.selectLeague(match.league)
                                bolaoLeagueFilter = match.league
                                currentTab = MainTab.BOLAO
                            }
                        )

                        AnimatedVisibility(
                            visible = state.inAppBanner != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            state.inAppBanner?.let { banner ->
                                Surface(
                                    color = activeTheme.brandFill,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        // Lido pelo TalkBack ao aparecer: é onde o app explica, por exemplo, por que recusou o Coringa.
                                        .semantics { liveRegion = LiveRegionMode.Polite }
                                        .clickable { viewModel.dismissBanner() }
                                ) {
                                    Text(
                                        text = banner,
                                        color = activeTheme.onBrandFill,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            ) { innerPadding ->
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) { page ->
                    Box(modifier = Modifier.nestedScroll(bandScrolls[page])) {
                    when (MainTab.entries[page]) {
                        MainTab.BOLAO -> MatchesAndPredictionsScreen(
                            matches = state.matches,
                            upcomingMatches = state.upcomingMatches,
                            userPredictions = state.userPredictions,
                            participants = state.participants,
                            selectedLeagueFilter = bolaoLeagueFilter,
                            onSelectLeagueFilter = { bolaoLeagueFilter = it },
                            isRefreshing = state.isRefreshing,
                            onRefresh = { viewModel.refreshLiveData() },
                            onSavePrediction = { id, h, a -> viewModel.savePrediction(id, h, a) },
                            onToggleJoker = { matchId -> viewModel.toggleJoker(matchId) },
                            espnOffline = state.espnOffline,
                            standings = state.standings.filterKeys { it in state.liveStandingLeagues && it.isRoundRobin },
                            pastMatches = state.pastMatches,
                            isLoadingPastMatches = state.isLoadingPastMatches,
                            onShowPast = { viewModel.loadPastMatches(fromUser = true) },
                            pendingVaultResults = state.pendingVaultResults,
                            onOpenVault = { viewModel.openRoundVault() },
                            goldenMatchId = state.goldenMatchId,
                            onSendLiveReaction = { emoji -> viewModel.sendLiveReaction(emoji) }
                        )
                        MainTab.TABELAS -> StandingsScreen(
                            selectedLeague = state.selectedLeague,
                            standings = state.standings,
                            notificationSettings = state.notificationSettings,
                            onSelectLeague = { viewModel.selectLeague(it) },
                            onToggleNotification = { league, enabled ->
                                viewModel.toggleLeagueNotification(league, enabled)
                            }
                        )
                        MainTab.CHAT -> ChatScreen(
                            messages = state.chatMessages,
                            roomState = state.roomState,
                            onSendMessage = { text -> viewModel.sendChatMessage(text) },
                            onSendQuickReaction = { reaction -> viewModel.sendQuickReaction(reaction) },
                            onRefreshChat = { viewModel.refreshChat() },
                            failedIds = state.chatFailedIds,
                            onRetry = { id -> viewModel.retryChatMessage(id) }
                        )
                        MainTab.LOJA -> ShopScreen(
                            user = user,
                            shopState = state.shopState,
                            dailyChallenges = state.dailyChallenges,
                            onClaimChallenge = { challengeId -> viewModel.claimDailyChallenge(challengeId) },
                            onBuyItem = { itemId -> viewModel.buyShopItem(itemId) },
                            onEquipItem = { itemId -> viewModel.equipShopItem(itemId) },
                            pendingLootBoxes = state.pendingLootBoxes,
                            onOpenLootBox = { showLootDialog = true }
                        )
                        MainTab.PERFIL -> Column(modifier = Modifier.fillMaxSize()) {
                            // OriginKit CircleShape Segmented Switch for GroupSubTab
                            val segActiveBg = activeTheme.brandFill
                            val segActiveFg = activeTheme.onBrandFill
                            Surface(
                                shape = CircleShape,
                                color = activeTheme.surfaceColor,
                                border = BorderStroke(1.dp, activeTheme.borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    GroupSubTab.entries.forEach { subTab ->
                                        val selected = subTab == groupSubTab
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) segActiveBg else Color.Transparent,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(CircleShape)
                                                .selectable(selected = selected, role = Role.Tab) { groupSubTab = subTab }
                                        ) {
                                            Text(
                                                text = subTab.label,
                                                color = if (selected) segActiveFg else activeTheme.textSecondaryColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 9.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            when (groupSubTab) {
                                GroupSubTab.AMIGOS -> FriendsScreen(
                                    participants = state.participants,
                                    matches = state.matches,
                                    roomState = state.roomState,
                                    roomSyncStatus = state.roomSyncStatus,
                                    currentWeekLabel = state.currentWeekLabel,
                                    lastWeekResult = state.lastWeekResult,
                                    roomPin = state.roomPin,
                                    onSetRoomPin = { pin -> viewModel.setRoomPin(pin) },
                                    onJoinRoom = { code -> viewModel.joinRoom(code) },
                                    onCreateRoom = { viewModel.createNewRoom() },
                                    onLeaveRoom = { viewModel.leaveRoom() },
                                    onSyncNow = { viewModel.syncRoomNow() },
                                    onRemoveParticipant = { uid, name ->
                                        viewModel.removeParticipantFromRoom(uid, name)
                                    },
                                    rankDeltas = state.rankDeltas
                                )
                                GroupSubTab.PERFIL -> ProfileAndNotificationsScreen(
                                    user = user,
                                    totalPoints = state.userTotalPoints,
                                    predictionsCount = state.userPredictions.size,
                                    userStats = state.userStats,
                                    roomState = state.roomState,
                                    roomSyncStatus = state.roomSyncStatus,
                                    notificationSettings = state.notificationSettings,
                                    equippedFrameAccentHex = equippedFrameAccentHex,
                                    onJoinRoom = { code -> viewModel.joinRoom(code) },
                                    onCreateRoom = { viewModel.createNewRoom() },
                                    onToggleNotification = { league, enabled ->
                                        viewModel.toggleLeagueNotification(league, enabled)
                                    },
                                    onUpdateProfilePhoto = { uri -> viewModel.updateProfilePhoto(uri) },
                                    onRemoveProfilePhoto = { viewModel.removeProfilePhoto() },
                                    onLogout = { viewModel.logout() }
                                )
                            }
                        }
                    }
                    }
                }
            }

            // Skiper UI Floating Pill Dock Navigation
            val hasPendingPredictions = remember(state.matches, state.userPredictions) {
                state.matches.any { it.status == MatchStatus.SCHEDULED && !state.userPredictions.containsKey(it.id) }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp, start = 16.dp, end = 16.dp)
            ) {
                val dockBg = if (activeTheme.isLightTheme) Color(0xF5FFFFFF) else Color(0xF2111115)
                val pillBg = activeTheme.brandFill
                val pillFg = activeTheme.onBrandFill
                Surface(
                    shape = CircleShape,
                    color = dockBg,
                    border = BorderStroke(1.dp, activeTheme.borderColor),
                    shadowElevation = 18.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            Surface(
                                shape = CircleShape,
                                color = if (selected) pillBg else Color.Transparent,
                                modifier = Modifier.selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    onClick = {
                                        currentTab = tab
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(tab.ordinal)
                                        }
                                    }
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(
                                        horizontal = if (selected) 14.dp else 11.dp,
                                        vertical = 9.dp
                                    )
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = if (selected) null else tab.label,
                                            tint = if (selected) pillFg else activeTheme.textSecondaryColor,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        if (tab == MainTab.BOLAO && hasPendingPredictions) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 2.dp, y = (-2).dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFF59E0B))
                                                    .semantics { contentDescription = "palpites pendentes" }
                                            )
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = fadeIn(tween(180)) + expandHorizontally(tween(180)),
                                        exit = fadeOut(tween(140)) + shrinkHorizontally(tween(140))
                                    ) {
                                        Row {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = tab.label,
                                                color = pillFg,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Live Reactions Overlay
            FloatingLiveReactionsOverlay(
                reactions = state.liveReactions,
                onDismiss = { id -> viewModel.dismissLiveReaction(id) }
            )

            // Real-time Goal Animation (triggers automatically when a live goal happens)
            state.activeGoalEvent?.let { goalEvent ->
                GoalAnimationOverlay(
                    event = goalEvent,
                    onDismiss = { viewModel.dismissGoalAnimation() }
                )
            }
                }
            }

            // In-App Update Modal (GitHub Releases Auto-Updater)
            state.availableUpdate?.let { updateInfo ->
                UpdateAvailableDialog(
                    update = updateInfo,
                    isDownloading = state.isDownloadingUpdate,
                    progress = state.updateDownloadProgress,
                    errorMessage = state.updateError,
                    onConfirmUpdate = { viewModel.startDownloadAndInstallUpdate() },
                    onDismiss = { viewModel.dismissUpdateDialog() }
                )
            }

            if (state.isVaultOpen && state.pendingVaultResults.isNotEmpty()) {
                RoundVaultRevealDialog(
                    items = state.pendingVaultResults,
                    shopBalance = state.shopState.availablePoints,
                    currentRank = state.currentUserRank,
                    onConfirmClaim = { viewModel.closeRoundVault(claim = true) },
                    onDismiss = { viewModel.closeRoundVault(claim = false) }
                )
            }

            if (showLootDialog) {
                MysteryLootBoxDialog(
                    pendingCount = state.pendingLootBoxes,
                    lastReward = state.lastLootReward,
                    onOpenBox = { viewModel.openMysteryLootBox() },
                    onDismiss = { showLootDialog = false }
                )
            }

            if (state.showWeeklyCeremony) {
                WeeklyCeremonyDialog(
                    lastWeekResult = state.lastWeekResult,
                    onDismiss = { viewModel.dismissWeeklyCeremony() }
                )
            }

            // Loading screen: pure black background with a spinning ball in the center
            AnimatedVisibility(
                visible = showSplashIntro,
                enter = EnterTransition.None,
                exit = fadeOut(animationSpec = tween(durationMillis = 250))
            ) {
                SplashIntroOverlay(
                    isLoading = state.isRefreshing,
                    onFinished = { showSplashIntro = false }
                )
            }
        }
        }
    }
}
