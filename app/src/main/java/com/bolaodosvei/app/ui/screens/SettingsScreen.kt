package com.bolaodosvei.app.ui.screens

import com.bolaodosvei.app.ui.theme.legibleHex
import com.bolaodosvei.app.ui.theme.EmeraldAccent
import com.bolaodosvei.app.ui.components.rememberReduceMotion
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.bolaodosvei.app.ui.components.ClubBandScroll
import com.bolaodosvei.app.ui.components.ClubBand
import com.bolaodosvei.app.ui.components.confirmHaptic
import com.bolaodosvei.app.ui.components.THEME_REVEAL_MS
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.semantics.clearAndSetSemantics
import java.text.Normalizer
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bolaodosvei.app.model.League
import com.bolaodosvei.app.model.UserAccount
import com.bolaodosvei.app.ui.components.BolaoLogoBadge
import com.bolaodosvei.app.ui.components.ClubThemeBackdrop
import com.bolaodosvei.app.ui.components.TeamCrest
import com.bolaodosvei.app.ui.components.UserAvatarBadge
import com.bolaodosvei.app.ui.theme.*

private enum class SettingsTab(val label: String) {
    THEMES("Temas dos Clubes"),
    EDIT_PROFILE("Editar Perfil")
}

private enum class ThemeFilter(val label: String, val league: League?) {
    ALL("Padrão & Todos", null),
    BRASILEIRAO("Brasileirão", League.BRASILEIRAO),
    PREMIER("Premier League", League.PREMIER_LEAGUE),
    LA_LIGA("La Liga", League.LA_LIGA),
    CHAMPIONS("Champions", League.CHAMPIONS_LEAGUE)
}

/** Minúsculas e sem acento, para a busca de time ("sao paulo" acha "São Paulo"). */
private fun String.semAcento(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        .lowercase()

@Composable
fun SettingsScreen(
    user: UserAccount,
    selectedThemeId: String,
    equippedFrameAccentHex: Long? = null,
    onSelectTheme: (AppThemePreset) -> Unit,
    onUpdateProfile: (String, Long, League) -> Result<UserAccount>,
    onUpdateProfilePhoto: (Uri) -> Unit,
    onRemoveProfilePhoto: () -> Unit,
    onBack: () -> Unit
) {
    val activeTheme = LocalBolaoTheme.current
    val ctaBg = activeTheme.brandFill
    val ctaFg = activeTheme.onBrandFill
    var currentTab by rememberSaveable { mutableStateOf(SettingsTab.THEMES) }
    // A faixa acompanha a rolagem da aba aberta; a lista recomeça do topo ao trocar de aba
    val bandScroll = remember { ClubBandScroll() }
    LaunchedEffect(currentTab) { bandScroll.offset = 0f }

    Box(modifier = Modifier.fillMaxSize()) {
        // Fundo calmo, como na tela principal: padrão e mascote atrás da lista rolando pareciam defeito
        Box(modifier = Modifier.fillMaxSize().background(activeTheme.backgroundBrush))
        Column(modifier = Modifier.fillMaxSize()) {
            // Faixa do clube atrás do cabeçalho e das abas, como na tela principal
            Box {
            ClubBand(theme = activeTheme, modifier = Modifier.matchParentSize(), scrollPx = { bandScroll.offset })
            Column(modifier = Modifier.statusBarsPadding()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = activeTheme.cardColor,
                    border = BorderStroke(1.dp, activeTheme.borderColor),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { onBack() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar",
                            tint = activeTheme.textPrimaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Configurações",
                    color = activeTheme.textPrimaryColor,
                    fontFamily = BolaoDisplayFontFamily,
                    fontSize = 20.sp
                )
            }

            // OriginKit Segmented Switch: Temas vs Editar Perfil
            Surface(
                shape = CircleShape,
                color = activeTheme.cardColor,
                border = BorderStroke(1.dp, activeTheme.borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SettingsTab.entries.forEach { tab ->
                        val selected = tab == currentTab
                        Surface(
                            shape = CircleShape,
                            color = if (selected) ctaBg else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable { currentTab = tab }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (tab == SettingsTab.THEMES) Icons.Default.Palette else Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (selected) ctaFg else activeTheme.textSecondaryColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.label,
                                    color = if (selected) ctaFg else activeTheme.textSecondaryColor,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            }
            }

            Box(modifier = Modifier.weight(1f).nestedScroll(bandScroll)) {
            when (currentTab) {
                SettingsTab.THEMES -> ThemesPickerSection(
                    selectedThemeId = selectedThemeId,
                    onSelectTheme = onSelectTheme
                )
                SettingsTab.EDIT_PROFILE -> EditProfileSection(
                    user = user,
                    equippedFrameAccentHex = equippedFrameAccentHex,
                    onSave = onUpdateProfile,
                    onUpdateProfilePhoto = onUpdateProfilePhoto,
                    onRemoveProfilePhoto = onRemoveProfilePhoto
                )
            }
            }
        }
    }
}

@Composable
private fun ThemesPickerSection(
    selectedThemeId: String,
    onSelectTheme: (AppThemePreset) -> Unit
) {
    val activeTheme = LocalBolaoTheme.current
    // Comemoração ao escolher o time (abrir o seletor não comemora): quando a revelação termina, o escudo carimba
    // (1,25 -> 1 com mola), o celular vibra e o nome do mascote sobe 16 dp
    val view = LocalView.current
    val reduceMotion = rememberReduceMotion()
    val crestScale = remember { Animatable(1f) }
    val mascotRise = remember { Animatable(1f) }
    // Só a escolha feita aqui comemora (o tema que chega por login ou sincronização, não)
    var pickedId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activeTheme.id) {
        // Uma rodada cortada no meio não deixa o escudo nem o nome do mascote pela metade
        crestScale.snapTo(1f)
        mascotRise.snapTo(1f)
        if (activeTheme.id != pickedId) return@LaunchedEffect
        pickedId = null
        if (reduceMotion) {
            view.confirmHaptic()
            return@LaunchedEffect
        }
        mascotRise.snapTo(0f)
        delay(THEME_REVEAL_MS.toLong())
        view.confirmHaptic()
        launch {
            crestScale.snapTo(1.25f)
            crestScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 400f))
        }
        delay(80)
        mascotRise.animateTo(1f, tween(300, easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)))
    }
    // Abre na liga do tema atual (o padrão cai no Brasileirão, onde ele aparece primeiro)
    var filter by rememberSaveable {
        mutableStateOf(ThemeFilter.entries.firstOrNull { it.league != null && it.league == activeTheme.league } ?: ThemeFilter.BRASILEIRAO)
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val filteredThemes = remember(filter, searchQuery) {
        val base = when (filter) {
            ThemeFilter.ALL -> ClubThemesCatalog.allThemes
            else -> listOf(DefaultAppTheme) + ClubThemesCatalog.allThemes.filter { it.league == filter.league }
        }
        // Pelo nome ou pelo mascote/apelido, sem acento: "urubu" e "timao" também acham o time
        val q = searchQuery.trim().semAcento()
        if (q.isEmpty()) base
        else ClubThemesCatalog.allThemes.filter { q in it.name.semAcento() || q in it.mascotName.semAcento() }
    }

    val rows = remember(filteredThemes) { filteredThemes.chunked(2) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Active Theme Preview Banner (Double-Nested Bento)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = activeTheme.cardColor,
                border = BorderStroke(1.dp, activeTheme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.padding(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.5.dp, activeTheme.brandFill),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        // Altura mínima, não fixa: com a fonte grande do sistema o cartão cresce em vez de cortar o texto
                        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 114.dp)) {
                            ClubThemeBackdrop(theme = activeTheme, modifier = Modifier.matchParentSize())
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                (if (activeTheme.isLightTheme) Color.White else Color.Black).copy(alpha = 0.80f),
                                                (if (activeTheme.isLightTheme) Color.White else Color.Black).copy(alpha = 0.35f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 114.dp)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.graphicsLayer { scaleX = crestScale.value; scaleY = crestScale.value }) {
                                    if (activeTheme.logoUrl.isNotBlank()) {
                                        TeamCrest(
                                            teamName = activeTheme.name,
                                            shortName = activeTheme.name.take(3),
                                            logoUrl = activeTheme.logoUrl,
                                            colorHex = activeTheme.accentHex,
                                            size = 44.dp
                                        )
                                    } else {
                                        BolaoLogoBadge(size = 44.dp)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f).padding(end = 68.dp)) {
                                    Text(
                                        text = "TEMA ATIVO",
                                        color = activeTheme.textSecondaryColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = activeTheme.name,
                                        color = activeTheme.textPrimaryColor,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = activeTheme.mascotName,
                                        color = activeTheme.brandText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.graphicsLayer {
                                            alpha = mascotRise.value
                                            translationY = (1f - mascotRise.value) * 16.dp.toPx()
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(5.dp))
                                    // Prévia de uso no lugar das bolinhas de cor: a seleção como ela fica no app
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clearAndSetSemantics { }
                                    ) {
                                        Surface(color = activeTheme.brandFill, shape = CircleShape) {
                                            Text(
                                                text = "Hoje",
                                                color = activeTheme.onBrandFill,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = "Amanhã",
                                            color = activeTheme.textSecondaryColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar time ou mascote", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = activeTheme.textSecondaryColor) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // League Filter Pills
        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    listOf(
                        ThemeFilter.BRASILEIRAO,
                        ThemeFilter.PREMIER,
                        ThemeFilter.LA_LIGA,
                        ThemeFilter.CHAMPIONS,
                        ThemeFilter.ALL
                    )
                ) { f ->
                    val selected = f == filter && searchQuery.isBlank()
                    val pillBg = if (selected) activeTheme.brandFill else activeTheme.cardColor
                    val pillFg = if (selected) activeTheme.onBrandFill else activeTheme.textSecondaryColor
                    Surface(
                        shape = CircleShape,
                        color = pillBg,
                        border = BorderStroke(1.dp, if (selected) pillBg else activeTheme.borderColor),
                        modifier = Modifier
                            .clip(CircleShape)
                            .selectable(selected = selected, role = Role.Tab) {
                                filter = f
                                searchQuery = ""
                            }
                    ) {
                        Text(
                            text = when (f) {
                                ThemeFilter.ALL -> "Todos"
                                ThemeFilter.BRASILEIRAO -> "Brasileirão"
                                ThemeFilter.PREMIER -> "Premier"
                                ThemeFilter.LA_LIGA -> "La Liga"
                                ThemeFilter.CHAMPIONS -> "Champions"
                            },
                            color = pillFg,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // 2-column grid of club theme cards
        items(rows, key = { pair -> pair.first().id }) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { preset ->
                    ClubThemeCard(
                        preset = preset,
                        isSelected = preset.id == selectedThemeId,
                        onClick = { if (preset.id != selectedThemeId && preset.id != pickedId) { pickedId = preset.id; onSelectTheme(preset) } },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        if (filteredThemes.isEmpty()) {
            item {
                Text(
                    text = "Nenhum time com “${searchQuery.trim()}”. Tente o nome do mascote (ex: Urubu, Galo) ou outra grafia.",
                    color = activeTheme.textSecondaryColor,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp)
                )
            }
        }
    }
}

@Composable
private fun ClubThemeCard(
    preset: AppThemePreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        if (isSelected) preset.brandFill else preset.borderColor, tween(150), label = "bordaDoTema"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = borderColor
        ),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            // Selecionável, não só clicável: o TalkBack diz qual tema está ativo
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 132.dp)) {
            ClubThemeBackdrop(theme = preset, modifier = Modifier.matchParentSize())

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                (if (preset.isLightTheme) Color.White else Color.Black).copy(alpha = 0.74f),
                                (if (preset.isLightTheme) Color.White else Color.Black).copy(alpha = 0.25f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 132.dp)
                    .padding(11.dp)
            ) {
                // Selo ATIVO entra com mola (0,85 -> 1 e opacidade) quando o tema é escolhido; sai em fade
                AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 400f), initialScale = 0.85f) + fadeIn(tween(120)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = preset.brandFill
                    ) {
                        Text(
                            text = "ATIVO",
                            color = preset.onBrandFill,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .heightIn(min = 110.dp)
                        .padding(end = if (preset.mascotType != ClubMascotType.NONE) 66.dp else 0.dp)
                ) {
                    if (preset.logoUrl.isNotBlank()) {
                        TeamCrest(
                            teamName = preset.name,
                            shortName = preset.name.take(3),
                            logoUrl = preset.logoUrl,
                            colorHex = preset.accentHex,
                            size = 36.dp
                        )
                    } else {
                        BolaoLogoBadge(size = 36.dp)
                    }

                    Column {
                        Text(
                            text = preset.name,
                            color = preset.textPrimaryColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = preset.mascotName,
                            color = preset.brandText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            lineHeight = 15.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditProfileSection(
    user: UserAccount,
    equippedFrameAccentHex: Long?,
    onSave: (String, Long, League) -> Result<UserAccount>,
    onUpdateProfilePhoto: (Uri) -> Unit,
    onRemoveProfilePhoto: () -> Unit
) {
    val activeTheme = LocalBolaoTheme.current
    val ctaBg = activeTheme.brandFill
    val ctaFg = activeTheme.onBrandFill

    var name by rememberSaveable(user.id, user.name) { mutableStateOf(user.name) }
    var selectedColor by rememberSaveable(user.id, user.avatarColorHex) { mutableLongStateOf(user.avatarColorHex) }
    var selectedLeague by rememberSaveable(user.id, user.favoriteLeague) { mutableStateOf(user.favoriteLeague) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(true) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let(onUpdateProfilePhoto)
    }

    // Nome de cada cor para o TalkBack (a cor sozinha não diz nada a quem não a vê).
    val badgeColors = listOf(
        0xFF00C853L to "verde",
        0xFFFFD600L to "amarelo",
        0xFF3B82F6L to "azul",
        0xFFEF4444L to "vermelho",
        0xFFA855F7L to "roxo",
        0xFFF97316L to "laranja"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = activeTheme.cardColor,
                border = BorderStroke(1.dp, activeTheme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = activeTheme.surfaceColor,
                        border = BorderStroke(1.dp, activeTheme.borderColor.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            UserAvatarBadge(
                                name = name.ifBlank { user.name },
                                colorHex = selectedColor,
                                photoPath = user.avatarImagePath,
                                frameAccentHex = equippedFrameAccentHex,
                                size = 78.dp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = user.email, color = activeTheme.textSecondaryColor, fontSize = 12.sp)

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { photoPickerLauncher.launch("image/*") },
                                    border = BorderStroke(1.dp, activeTheme.borderColor),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("Foto da Galeria", color = activeTheme.textPrimaryColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                if (!user.avatarImagePath.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = onRemoveProfilePhoto,
                                        border = BorderStroke(1.dp, LiveRed.copy(alpha = 0.65f)),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text("Remover", color = LiveRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it; statusMsg = null },
                                label = { Text("Nome ou apelido") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Cor do seu escudo de perfil",
                                color = activeTheme.textSecondaryColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.Start)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                badgeColors.forEach { (hex, colorName) ->
                                    val chosen = hex == selectedColor
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .border(
                                                width = if (chosen) 3.dp else 1.dp,
                                                color = if (chosen) ctaBg else Color.Transparent,
                                                shape = CircleShape
                                            )
                                            .selectable(selected = chosen, role = Role.RadioButton) { selectedColor = hex }
                                            .semantics { contentDescription = "Cor $colorName" }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Liga favorita",
                                color = activeTheme.textSecondaryColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.Start)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(League.entries) { league ->
                                    val selected = selectedLeague == league
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) ctaBg else activeTheme.cardColor,
                                        border = BorderStroke(1.dp, if (selected) ctaBg else activeTheme.borderColor),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { selectedLeague = league }
                                    ) {
                                        Text(
                                            text = league.shortName,
                                            color = if (selected) ctaFg else activeTheme.textSecondaryColor,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            if (statusMsg != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = statusMsg!!,
                                    // Sucesso em verde e erro em vermelho legíveis no tema (a cor do clube verde fazia o erro parecer sucesso)
                                    color = if (statusOk) EmeraldAccent
                                    else Color(legibleHex(0xFFFF3D57L, listOf(activeTheme.cardHex, activeTheme.surfaceHex))),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Spacer(modifier = Modifier.height(18.dp))
                            Button(
                                onClick = {
                                    val res = onSave(name, selectedColor, selectedLeague)
                                    statusOk = res.isSuccess
                                    statusMsg = res.fold(
                                        onSuccess = { "Alterações salvas!" },
                                        onFailure = { it.message ?: "Erro ao salvar" }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ctaBg,
                                    contentColor = ctaFg
                                ),
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Salvar Perfil", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
