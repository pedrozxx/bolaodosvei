import PhotosUI
import SwiftUI
import UIKit

// MARK: - 60fps NSCache Image Loader (Club Crests & Base64 Avatars)

private final class CrestImageCache {
    static let shared = CrestImageCache()
    private let cache = NSCache<NSString, UIImage>()

    private init() {
        cache.countLimit = 180
        cache.totalCostLimit = 24 * 1024 * 1024
    }

    func image(forKey key: String) -> UIImage? {
        cache.object(forKey: key as NSString)
    }

    func insert(_ image: UIImage, forKey key: String) {
        cache.setObject(image, forKey: key as NSString)
    }

    func decodedBase64Image(_ base64: String) -> UIImage? {
        let key = "b64_\(base64.prefix(32))_\(base64.count)"
        if let cached = image(forKey: key) {
            return cached
        }
        guard let data = Data(base64Encoded: base64),
              let uiImage = UIImage(data: data) else {
            return nil
        }
        insert(uiImage, forKey: key)
        return uiImage
    }
}

private struct CachedAsyncImage<Placeholder: View>: View {
    let urlString: String
    let size: CGFloat
    @ViewBuilder let placeholder: () -> Placeholder

    @State private var loadedImage: UIImage?

    var body: some View {
        Group {
            if let uiImage = loadedImage ?? CrestImageCache.shared.image(forKey: urlString) {
                Image(uiImage: uiImage)
                    .resizable()
                    .scaledToFit()
                    .frame(width: size, height: size)
            } else {
                placeholder()
                    .task(id: urlString) {
                        await loadIfNeeded()
                    }
            }
        }
    }

    private func loadIfNeeded() async {
        guard !urlString.isEmpty else { return }
        if let cached = CrestImageCache.shared.image(forKey: urlString) {
            loadedImage = cached
            return
        }
        guard let url = URL(string: urlString) else { return }
        do {
            let (data, response) = try await URLSession.shared.data(from: url)
            guard let http = response as? HTTPURLResponse,
                  (200...299).contains(http.statusCode),
                  let image = UIImage(data: data) else {
                return
            }
            CrestImageCache.shared.insert(image, forKey: urlString)
            await MainActor.run {
                loadedImage = image
            }
        } catch {
            // Keep monogram fallback on network error
        }
    }
}

// MARK: - Design Tokens (OriginKit / Templens / Skiper Matte Obsidian)

/// Cores do escudo do perfil (cadastro e Editar Perfil), com o nome que o VoiceOver lê.
private let avatarPalette: [UInt64] = [
    0xFF00C853, 0xFF38BDF8, 0xFFF59E0B, 0xFFEF4444, 0xFFA855F7, 0xFF06B6D4
]
private let avatarColorNames: [UInt64: String] = [
    0xFF00C853: "verde", 0xFF38BDF8: "azul", 0xFFF59E0B: "âmbar",
    0xFFEF4444: "vermelho", 0xFFA855F7: "roxo", 0xFF06B6D4: "ciano"
]

/// Cores do app. Seguem o tema escolhido (ActiveTheme); no "Preto Gradiente" ficam exatamente as de antes.
/// Verde e dourado nos temas claros são as versões escuras do Android (#065F46 e #92400E): o neon some no branco.
private enum ObsidianTheme {
    private static var theme: AppThemePreset { ActiveTheme.preset }
    private static var isDefault: Bool { theme.id == ClubThemesCatalog.defaultTheme.id }

    static var background: Color { isDefault ? Color(rgbHex: 0x09090B) : Color(argbHex: theme.gradientTop) }
    static var surface: Color { isDefault ? Color(rgbHex: 0x121216) : Color(argbHex: theme.card) }
    static var surfaceElevated: Color { isDefault ? Color(rgbHex: 0x18181D) : Color(argbHex: theme.surface) }
    static var border: Color { isDefault ? Color(rgbHex: 0x222226) : Color(argbHex: theme.border) }
    static var emerald: Color { theme.isLightTheme ? Color(rgbHex: 0x065F46) : Color(rgbHex: 0x00E676) }
    static var gold: Color { theme.isLightTheme ? Color(rgbHex: 0x92400E) : Color(rgbHex: 0xFFD600) }
    /// Vermelho de erro: o de sempre no tema padrão; mais escuro nos claros e mais claro nos escuros de clube
    /// (o #EF4444 dá 3,2 a 3,8:1 no branco e 4,15:1 no card do Man City). Pior caso: 4,97:1 no card do padrão.
    static var crimson: Color {
        if isDefault { return Color(rgbHex: 0xEF4444) }
        return theme.isLightTheme ? Color(rgbHex: 0xB91C1C) : Color(rgbHex: 0xF87171)
    }
    static var textPrimary: Color { isDefault ? Color.white : Color(argbHex: theme.textPrimary) }
    static var textSecondary: Color { isDefault ? Color(rgbHex: 0xA1A1AA) : Color(argbHex: theme.textSecondary) }
    /// Texto sobre fundo verde ou dourado: preto no tema escuro, branco no claro (onde eles escurecem).
    static var onAccent: Color { theme.isLightTheme ? .white : .black }
    static var isLight: Bool { theme.isLightTheme }
    /// Texto sobre a cor de destaque do clube (chips, selos): preto ou branco, o de maior contraste.
    /// Papéis da cor do clube (o contrato de contraste vale nos 68 temas, como no Android).
    static var brandFill: Color { theme.brandFill }
    static var onBrandFill: Color { theme.onBrandFill }
    static var brandText: Color { theme.brandText }
}

private enum AppTab: String, CaseIterable, Identifiable {
    case bolao = "Bolão"
    case standings = "Tabelas"
    case chat = "Chat"
    case shop = "Loja"
    case group = "Grupo"

    var id: String { rawValue }

    var iconName: String {
        switch self {
        case .bolao: return "sportscourt.fill"
        case .standings: return "list.number"
        case .chat: return "bubble.left.and.bubble.right.fill"
        case .shop: return "bag.fill"
        case .group: return "person.3.fill"
        }
    }
}

// MARK: - Root ContentView

struct ContentView: View {
    @EnvironmentObject private var viewModel: BolaoViewModel
    @State private var selectedTab: AppTab = .bolao
    @StateObject private var bandScrolls = BandScrolls()

    var body: some View {
        ZStack(alignment: .bottom) {
            // Fundo calmo (só o degradê do clube) e a faixa do clube no topo, atrás do ticker
            if viewModel.selectedThemeId == ClubThemesCatalog.defaultTheme.id {
                ObsidianTheme.background.ignoresSafeArea()
            } else {
                LinearGradient(
                    colors: [
                        Color(argbHex: viewModel.activeTheme.gradientTop),
                        Color(argbHex: viewModel.activeTheme.gradientMid),
                        Color(argbHex: viewModel.activeTheme.gradientBottom)
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .ignoresSafeArea()
            }
            VStack {
                ScrollingClubBand(theme: viewModel.activeTheme, scroll: bandScrolls[selectedTab])
                    .frame(height: 190)
                Spacer()
            }
            .ignoresSafeArea(edges: .top)

            if viewModel.currentUser == nil {
                AuthGateView()
            } else {
                VStack(spacing: 0) {
                    HStack(spacing: 8) {
                        if !viewModel.activeTheme.logoUrl.isEmpty {
                            TeamCrestView(
                                logoUrl: viewModel.activeTheme.logoUrl,
                                shortName: String(viewModel.activeTheme.name.prefix(3)).uppercased(),
                                colorHex: viewModel.activeTheme.accent,
                                size: 30
                            )
                            .accessibilityLabel("Escudo do \(viewModel.activeTheme.name)")
                        }
                        DynamicIslandTicker(
                            matches: viewModel.matches,
                            accent: ObsidianTheme.brandText,
                            themeTag: viewModel.selectedTheme.badgeTag,
                            streakCount: viewModel.streakState.currentStreak,
                            iceShields: viewModel.streakState.iceShields
                        )
                        Button {
                            viewModel.showSettings = true
                        } label: {
                            Image(systemName: "gearshape.fill")
                                .font(.headline)
                                .foregroundColor(ObsidianTheme.textPrimary)
                                .frame(width: 40, height: 40)
                                .background(ObsidianTheme.surfaceElevated, in: Circle())
                                .overlay(Circle().stroke(ObsidianTheme.border, lineWidth: 1))
                        }
                        .accessibilityLabel("Configurações")
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                    .padding(.bottom, 6)

                    TabView(selection: $selectedTab) {
                        BolaoMatchesView()
                            .environment(\.bandScroll, bandScrolls[AppTab.bolao])
                            .tag(AppTab.bolao)
                        StandingsView()
                            .environment(\.bandScroll, bandScrolls[AppTab.standings])
                            .tag(AppTab.standings)
                        ChatRoomView()
                            .environment(\.bandScroll, bandScrolls[AppTab.chat])
                            .tag(AppTab.chat)
                        ShopAndChallengesView()
                            .environment(\.bandScroll, bandScrolls[AppTab.shop])
                            .tag(AppTab.shop)
                        GroupAndProfileView()
                            .environment(\.bandScroll, bandScrolls[AppTab.group])
                            .tag(AppTab.group)
                    }
                    .tabViewStyle(.page(indexDisplayMode: .never))
                    .animation(.spring(response: 0.3, dampingFraction: 0.86), value: selectedTab)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                }

                FloatingPillDock(selectedTab: $selectedTab, accent: ObsidianTheme.brandFill)
                    .padding(.horizontal, 16)
                    .padding(.bottom, 10)
            }

            if let banner = viewModel.bannerMessage {
                VStack {
                    Text(banner)
                        .font(.caption.weight(.semibold))
                        .foregroundColor(ObsidianTheme.onBrandFill)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(ObsidianTheme.brandFill, in: Capsule())
                        .shadow(color: .black.opacity(0.45), radius: 10, y: 4)
                        .padding(.top, 12)
                    Spacer()
                }
                .transition(.move(edge: .top).combined(with: .opacity))
                .animation(.spring(response: 0.3), value: viewModel.bannerMessage)
            }

            if let update = viewModel.availableUpdate {
                UpdateAvailableModal(update: update) {
                    viewModel.dismissUpdateDialog()
                }
                .zIndex(50)
            }

            if viewModel.isVaultOpen && !viewModel.pendingVaultResults.isEmpty {
                RoundVaultRevealModal(
                    items: viewModel.pendingVaultResults,
                    shopBalance: viewModel.shopState.availablePoints,
                    currentRank: viewModel.currentUserRank,
                    onConfirmClaim: { viewModel.closeRoundVault(claim: true) },
                    onDismiss: { viewModel.closeRoundVault(claim: false) }
                )
                .zIndex(60)
            }

            if let lootReward = viewModel.lastLootReward {
                MysteryLootModal(reward: lootReward) {
                    viewModel.dismissLootReward()
                }
                .zIndex(65)
            }

            if viewModel.showWeeklyCeremony, let lastWeek = viewModel.lastWeekResult {
                WeeklyCeremonyModal(
                    lastWeek: lastWeek,
                    currentWeekLabel: viewModel.currentWeekLabel
                ) {
                    viewModel.dismissWeeklyCeremony()
                }
                .zIndex(70)
            }

            if !viewModel.liveReactions.isEmpty {
                VStack {
                    Spacer()
                    HStack(spacing: 8) {
                        ForEach(viewModel.liveReactions.suffix(4)) { ev in
                            Text("\(ev.emoji) \(ev.senderName.components(separatedBy: " ").first ?? ev.senderName)")
                                .font(.caption2.bold())
                                .foregroundColor(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(ObsidianTheme.surfaceElevated.opacity(0.95), in: Capsule())
                                .overlay(Capsule().stroke(ObsidianTheme.border, lineWidth: 1))
                        }
                    }
                    .padding(.bottom, 76)
                }
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .allowsHitTesting(false)
                .zIndex(40)
            }
        }
        // Trocar o tema recria as telas, que releem as cores do ObsidianTheme.
        .id(viewModel.selectedThemeId)
        // Fora do .id (lá dentro ele nasceria com o valor novo e nunca dispararia): as telas recriadas voltam ao topo
        .onChange(of: viewModel.selectedThemeId) { _ in bandScrolls.reset() }
        // Fora do .id: trocar o tema não recria a tela de Configurações (busca, filtro e edição ficam).
        .sheet(isPresented: $viewModel.showSettings) {
            SettingsSheet().environmentObject(viewModel)
        }
    }
}

// MARK: - Configurações (Temas dos Clubes e Editar Perfil)

private struct SettingsSheet: View {
    private enum Section { case themes, profile }

    @EnvironmentObject private var viewModel: BolaoViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var section: Section = .themes
    @StateObject private var bandScroll = BandScroll()
    @State private var name = ""
    @State private var colorHex: UInt64 = 0xFF00C853
    @State private var league: League = .brasileirao

    private var trimmedName: String { name.trimmingCharacters(in: .whitespacesAndNewlines) }

    private var hasChanges: Bool {
        guard let user = viewModel.currentUser else { return false }
        return trimmedName != user.name || colorHex != user.avatarColorHex || league != user.favoriteLeague
    }

    var body: some View {
        ZStack {
            ObsidianTheme.background.ignoresSafeArea()
            // Faixa do clube no topo, como na tela principal e no Android
            VStack {
                ScrollingClubBand(theme: viewModel.activeTheme, scroll: bandScroll)
                    .frame(height: 160)
                Spacer()
            }
            .ignoresSafeArea(edges: .top)
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack {
                        Text("Configurações")
                            .font(.title2.bold())
                            .foregroundColor(ObsidianTheme.textPrimary)
                        Spacer()
                        Button("Fechar") { dismiss() }
                            .font(.subheadline.weight(.semibold))
                            .foregroundColor(ObsidianTheme.brandText)
                    }

                    Picker("Seção", selection: $section) {
                        Text("Temas dos Clubes").tag(Section.themes)
                        Text("Editar Perfil").tag(Section.profile)
                    }
                    .pickerStyle(.segmented)

                    if section == .themes {
                        ThemePickerSection()
                    } else {
                    if let user = viewModel.currentUser {
                        HStack(spacing: 14) {
                            UserAvatarView(
                                name: trimmedName.isEmpty ? user.name : trimmedName,
                                colorHex: colorHex,
                                photoPath: user.avatarImagePath,
                                photoBase64: nil, // a foto do próprio usuário é o arquivo local
                                frameId: viewModel.shopState.equippedFrameId,
                                size: 56
                            )
                            VStack(alignment: .leading, spacing: 4) {
                                Text(trimmedName.isEmpty ? user.name : trimmedName)
                                    .font(.headline)
                                    .foregroundColor(ObsidianTheme.textPrimary)
                                Text(user.email)
                                    .font(.caption)
                                    .foregroundColor(ObsidianTheme.textSecondary)
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("Nome ou apelido")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(ObsidianTheme.textSecondary)
                        TextField("Seu nome ou apelido", text: $name)
                            .textInputAutocapitalization(.words)
                            .textFieldStyle(ObsidianTextFieldStyle())
                        if trimmedName.count < 2 {
                            Text("O nome precisa de pelo menos 2 letras.")
                                .font(.caption2)
                                .foregroundColor(ObsidianTheme.crimson)
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("Cor do escudo")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(ObsidianTheme.textSecondary)
                        HStack(spacing: 12) {
                            ForEach(avatarPalette, id: \.self) { hex in
                                Button {
                                    colorHex = hex
                                } label: {
                                    Circle()
                                        .fill(Color(argbHex: hex))
                                        .frame(width: 32, height: 32)
                                        .overlay(Circle().stroke(ObsidianTheme.textPrimary, lineWidth: colorHex == hex ? 2.5 : 0))
                                        .frame(width: 44, height: 44) // área de toque mínima da Apple
                                        .contentShape(Rectangle())
                                }
                                .accessibilityLabel("Cor \(avatarColorNames[hex] ?? "")")
                                .accessibilityAddTraits(colorHex == hex ? .isSelected : [])
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("Liga favorita")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(ObsidianTheme.textSecondary)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(League.allCases) { item in
                                    Button {
                                        league = item
                                    } label: {
                                        Text(item.shortName)
                                            .font(.caption.weight(.semibold))
                                            .foregroundColor(league == item ? .black : ObsidianTheme.textPrimary)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(
                                                league == item ? item.accentColor : ObsidianTheme.surfaceElevated,
                                                in: Capsule()
                                            )
                                    }
                                    .accessibilityAddTraits(league == item ? .isSelected : [])
                                }
                            }
                        }
                    }

                    Button {
                        // Fecha só se salvou: se der erro, a edição continua na tela com o aviso.
                        if viewModel.updateProfile(name: trimmedName, colorHex: colorHex, favoriteLeague: league) {
                            dismiss()
                        }
                    } label: {
                        Text("Salvar perfil")
                            .font(.headline)
                            .foregroundColor(ObsidianTheme.onBrandFill)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(ObsidianTheme.brandFill, in: RoundedRectangle(cornerRadius: 14))
                    }
                    .disabled(trimmedName.count < 2 || !hasChanges)
                    .opacity(trimmedName.count < 2 || !hasChanges ? 0.5 : 1)
                    }
                }
                .background(BandScrollReader())
                .padding(20)
            }
            .coordinateSpace(name: BandScroll.space)
            .environment(\.bandScroll, bandScroll)
        }
        .preferredColorScheme(viewModel.activeTheme.isLightTheme ? .light : .dark)
        .onAppear {
            guard let user = viewModel.currentUser else { return }
            name = user.name
            colorHex = user.avatarColorHex
            league = user.favoriteLeague
        }
    }
}

/// Seletor de temas: o ativo no topo, busca, filtro por liga e a grade dos clubes (como no Android).
private struct ThemePickerSection: View {
    @EnvironmentObject private var viewModel: BolaoViewModel
    @State private var query = ""
    @State private var leagueFilter: League? = .brasileirao
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var stamp: CGFloat = 1
    @State private var mascotShown = true
    /// Só a escolha feita aqui comemora (o tema que chega por login ou sincronização, não).
    @State private var pickedId: String?
    /// Ficha da comemoração: uma escolha nova cancela a anterior (sem vibrar duas vezes).
    @State private var celebration = 0

    /// nil = Todos.
    private let filters: [League?] = [.brasileirao, .premierLeague, .laLiga, .championsLeague, nil]

    /// Com busca digitada o filtro de liga não vale (como no Android), então nenhum chip fica marcado.
    private func isChipOn(_ item: League?) -> Bool {
        query.trimmingCharacters(in: .whitespaces).isEmpty && leagueFilter == item
    }

    private var visibleThemes: [AppThemePreset] {
        let q = query.trimmingCharacters(in: .whitespaces)
        return ClubThemesCatalog.allThemes.filter { theme in
            // Ignora maiúscula e acento: "sao paulo" acha "São Paulo", "gremio" acha "Grêmio".
            if !q.isEmpty { return theme.name.localizedStandardContains(q) || theme.mascotName.localizedStandardContains(q) }
            return leagueFilter == nil || theme.league == nil || theme.league == leagueFilter
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            ThemeCard(theme: viewModel.activeTheme, isActive: true, height: 120, showsUsage: true, stamp: stamp, mascotShown: mascotShown)

            TextField("Buscar time ou mascote", text: $query)
                .textFieldStyle(ObsidianTextFieldStyle())

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(filters, id: \.self) { item in
                        Button {
                            leagueFilter = item
                            query = "" // como no Android: tocar na liga troca a busca pelo filtro
                        } label: {
                            Text(item?.shortName ?? "Todos")
                                .font(.footnote.weight(.semibold))
                                .foregroundColor(isChipOn(item) ? ObsidianTheme.onBrandFill : ObsidianTheme.textPrimary)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(
                                    isChipOn(item) ? ObsidianTheme.brandFill : ObsidianTheme.surfaceElevated,
                                    in: Capsule()
                                )
                        }
                        .accessibilityAddTraits(isChipOn(item) ? .isSelected : [])
                    }
                }
            }

            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                ForEach(visibleThemes) { theme in
                    Button {
                        guard theme.id != viewModel.selectedThemeId else { return } // o tema ativo não refaz nada
                        pickedId = theme.id
                        ThemeReveal.change(reduceMotion: reduceMotion) { viewModel.selectTheme(theme) }
                    } label: {
                        ThemeCard(theme: theme, isActive: theme.id == viewModel.selectedThemeId, height: 150)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Tema \(theme.name), \(theme.mascotName)")
                    .accessibilityAddTraits(theme.id == viewModel.selectedThemeId ? .isSelected : [])
                }
            }

            if visibleThemes.isEmpty {
                Text("Nenhum time com “\(query.trimmingCharacters(in: .whitespaces))”. Tente o nome do mascote (ex: Urubu, Galo) ou outra grafia.")
                    .font(.subheadline)
                    .foregroundColor(ObsidianTheme.textSecondary)
                    .padding(.vertical, 24)
            }
        }
        // Abre na liga do tema atual (o padrão cai no Brasileirão, onde ele aparece primeiro), como no Android
        .onAppear {
            let league = viewModel.activeTheme.league
            leagueFilter = filters.contains(league) && league != nil ? league : .brasileirao
            ThemeReveal.trackTouches()
        }
        .onDisappear {
            ThemeReveal.stopTrackingTouches()
            celebration += 1 // fechou o seletor: a comemoração pendente não vibra mais
        }
        .onChange(of: viewModel.selectedThemeId) { id in
            guard id == pickedId else { return }
            pickedId = nil
            celebrate()
        }
    }

    /// Comemoração ao escolher o time (abrir o seletor não comemora): quando a revelação termina, o escudo carimba
    /// (1,25 -> 1 com mola), o celular vibra e o nome do mascote sobe 16 pt. Igual ao Android.
    private func celebrate() {
        celebration += 1
        let token = celebration
        stamp = 1
        mascotShown = reduceMotion // com Reduzir Movimento o nome não some: só a vibração, como no Android
        DispatchQueue.main.asyncAfter(deadline: .now() + ThemeReveal.duration) {
            guard token == celebration else { return }
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            guard !reduceMotion else { return }
            stamp = 1.25
            DispatchQueue.main.async {
                withAnimation(.spring(response: 0.31, dampingFraction: 0.45)) { stamp = 1 }
                withAnimation(.timingCurve(0, 0, 0.2, 1, duration: 0.3).delay(0.08)) { mascotShown = true }
            }
        }
    }
}

/// Card de um tema, com as cores do PRÓPRIO tema (não as do tema ativo).
private struct ThemeCard: View {
    let theme: AppThemePreset
    let isActive: Bool
    var height: CGFloat = 150
    /// Prévia de uso no cartão do tema ativo: a seleção como ela fica no app.
    var showsUsage = false
    /// Comemoração (só no cartão do tema ativo): escala do escudo e o nome do mascote no lugar.
    var stamp: CGFloat = 1
    var mascotShown = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack(alignment: .topLeading) {
            ClubThemeBackdrop(theme: theme)
            // Faixa sob o texto, como o Android: o nome não briga com o padrão de fundo.
            LinearGradient(
                colors: [.clear, Color(argbHex: theme.card).opacity(theme.isLightTheme ? 0.75 : 0.85)],
                startPoint: .center,
                endPoint: .bottom
            )

            VStack(alignment: .leading, spacing: 4) {
                Group {
                if let url = URL(string: theme.logoUrl), !theme.logoUrl.isEmpty {
                    AsyncImage(url: url) { image in
                        image.resizable().scaledToFit()
                    } placeholder: {
                        Color.clear
                    }
                    .frame(width: 34, height: 34)
                } else {
                    Image(systemName: "soccerball")
                        .font(.title2)
                        .foregroundColor(Color(argbHex: theme.accent))
                        .frame(width: 34, height: 34)
                }
                }
                .scaleEffect(stamp)
                Spacer(minLength: 0)
                Text(theme.name)
                    .font(.headline)
                    .foregroundColor(Color(argbHex: theme.textPrimary))
                    .lineLimit(2) // "Bayern de Munique", "Atlético Madrid": uma linha cortava no iPhone pequeno
                    .minimumScaleFactor(0.85)
                Text(theme.mascotName)
                    .font(.footnote.weight(.semibold))
                    .foregroundColor(theme.brandText)
                    .lineLimit(2)
                    .opacity(mascotShown ? 1 : 0)
                    .offset(y: mascotShown ? 0 : 16)
                if showsUsage {
                    HStack(spacing: 12) {
                        Text("Hoje")
                            .font(.footnote.weight(.bold))
                            .foregroundColor(theme.onBrandFill)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 4)
                            .background(theme.brandFill, in: Capsule())
                        Text("Amanhã")
                            .font(.footnote.weight(.semibold))
                            .foregroundColor(Color(argbHex: theme.textSecondary))
                    }
                    .padding(.top, 4)
                    .accessibilityHidden(true)
                }
            }
            .padding(12)
            .padding(.trailing, theme.mascotAsset == nil ? 0 : 54) // não passa por cima do mascote (Android: 66 dp)

            if isActive {
                Text("ATIVO")
                    .font(.caption.weight(.heavy))
                    .foregroundColor(theme.onBrandFill)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(theme.brandFill, in: Capsule())
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .transition(.scale(scale: 0.85, anchor: .topTrailing).combined(with: .opacity))
            }
        }
        .frame(minHeight: height)
        .clipShape(RoundedRectangle(cornerRadius: 18))
        .overlay(
            RoundedRectangle(cornerRadius: 18)
                .stroke(isActive ? theme.brandFill : Color(argbHex: theme.border), lineWidth: isActive ? 2.5 : 1)
                .animation(.easeOut(duration: 0.15), value: isActive)
        )
        // Selo ATIVO entra com mola (0,85 -> 1 e opacidade) quando o tema é escolhido, como no Android
        .animation(reduceMotion ? .easeOut(duration: 0.15) : .spring(response: 0.31, dampingFraction: 0.6), value: isActive)
    }
}

// MARK: - Dynamic Island Live Ticker (Conditional Pulse ONLY when liveCount > 0)

private struct DynamicIslandTicker: View {
    let matches: [Match]
    let accent: Color
    let themeTag: String
    let streakCount: Int
    let iceShields: Int

    @State private var isPulsing = false

    private var liveMatches: [Match] {
        matches.filter { $0.isLiveNow }
    }

    var body: some View {
        HStack(spacing: 10) {
            Circle()
                .fill(liveMatches.isEmpty ? ObsidianTheme.textSecondary.opacity(0.45) : ObsidianTheme.crimson)
                .frame(width: 8, height: 8)
                .opacity(liveMatches.isEmpty ? 0.45 : (isPulsing ? 0.35 : 1.0))

            if let first = liveMatches.first {
                Text("AO VIVO (\(liveMatches.count))")
                    .font(.caption2.weight(.bold).monospacedDigit())
                    .foregroundColor(ObsidianTheme.crimson)
                Text("\(first.homeTeam.shortName) \(first.homeScore)-\(first.awayScore) \(first.awayTeam.shortName) • \(first.minute)'")
                    .font(.caption.weight(.semibold).monospacedDigit())
                    .foregroundColor(ObsidianTheme.textPrimary)
                    .lineLimit(1)
            } else {
                Text("BOLÃO DOS VÉI")
                    .font(.caption2.weight(.bold))
                    .foregroundColor(accent)
                Text("\(matches.count) jogos hoje")
                    .font(.caption.monospacedDigit())
                    .foregroundColor(ObsidianTheme.textSecondary)
            }

            Spacer()

            Text("🔥\(streakCount) • 🧊\(iceShields)")
                .accessibilityLabel("Sequência de \(streakCount) \(streakCount == 1 ? "dia" : "dias"), \(iceShields) \(iceShields == 1 ? "escudo de gelo" : "escudos de gelo")")
                .font(.caption2.weight(.bold).monospacedDigit())
                .foregroundColor(ObsidianTheme.gold)
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(ObsidianTheme.gold.opacity(0.14), in: Capsule())

            Text(themeTag)
                .font(.caption2.weight(.bold))
                .foregroundColor(ObsidianTheme.onBrandFill)
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(ObsidianTheme.brandFill, in: Capsule())
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(ObsidianTheme.surfaceElevated, in: Capsule())
        .overlay(Capsule().stroke(ObsidianTheme.border, lineWidth: 1))
        .onAppear { updatePulseState() }
        .onChange(of: liveMatches.count) { _ in updatePulseState() }
    }

    private func updatePulseState() {
        if liveMatches.isEmpty {
            withAnimation(.none) {
                isPulsing = false
            }
        } else {
            withAnimation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true)) {
                isPulsing = true
            }
        }
    }
}

// MARK: - Floating Pill Dock

private struct FloatingPillDock: View {
    @Binding var selectedTab: AppTab
    let accent: Color

    var body: some View {
        HStack(spacing: 4) {
            ForEach(AppTab.allCases) { tab in
                let isSelected = (selectedTab == tab)
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
                        selectedTab = tab
                    }
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: tab.iconName)
                            .font(.system(size: 15, weight: .semibold))
                        Text(tab.rawValue)
                            .font(.system(size: 10, weight: .semibold))
                    }
                    .foregroundColor(isSelected ? ObsidianTheme.onBrandFill : ObsidianTheme.textSecondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(
                        isSelected ? accent : Color.clear,
                        in: Capsule()
                    )
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
        .padding(6)
        .background(.ultraThinMaterial, in: Capsule())
        .background(ObsidianTheme.surface.opacity(0.9), in: Capsule())
        .overlay(Capsule().stroke(ObsidianTheme.border, lineWidth: 1))
        .shadow(color: .black.opacity(0.55), radius: 16, y: 8)
    }
}

// MARK: - Auth Gate View

private struct AuthGateView: View {
    @EnvironmentObject private var viewModel: BolaoViewModel
    @State private var isRegisterMode = false
    @State private var name = ""
    @State private var email = ""
    @State private var password = ""
    @State private var selectedLeague: League = .brasileirao
    @State private var selectedColorHex: UInt64 = 0xFF00C853

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                VStack(spacing: 8) {
                    Image(systemName: "trophy.fill")
                        .font(.system(size: 44))
                        .foregroundColor(ObsidianTheme.brandText)
                    Text("Bolão dos Véi")
                        .font(.title.bold())
                        .foregroundColor(ObsidianTheme.textPrimary)
                    Text("Palpites ao vivo, Coringa 2x e sala sincronizada com Android.")
                        .font(.subheadline)
                        .foregroundColor(ObsidianTheme.textSecondary)
                        .multilineTextAlignment(.center)
                }
                .padding(.top, 36)

                VStack(spacing: 14) {
                    Picker("Modo", selection: $isRegisterMode) {
                        Text("Entrar").tag(false)
                        Text("Criar Conta").tag(true)
                    }
                    .pickerStyle(.segmented)

                    if isRegisterMode {
                        TextField("Seu nome ou apelido", text: $name)
                            .textFieldStyle(ObsidianTextFieldStyle())
                    }

                    TextField("E-mail", text: $email)
                        .keyboardType(.emailAddress)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .textFieldStyle(ObsidianTextFieldStyle())

                    SecureField("Senha (mín. 4 caracteres)", text: $password)
                        .textFieldStyle(ObsidianTextFieldStyle())

                    if isRegisterMode {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Liga favorita")
                                .font(.caption.weight(.semibold))
                                .foregroundColor(ObsidianTheme.textSecondary)
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(League.allCases) { league in
                                        Button {
                                            selectedLeague = league
                                        } label: {
                                            Text(league.shortName)
                                                .font(.caption.weight(.semibold))
                                                .foregroundColor(selectedLeague == league ? .black : ObsidianTheme.textPrimary)
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 6)
                                                .background(
                                                    selectedLeague == league ? league.accentColor : ObsidianTheme.surfaceElevated,
                                                    in: Capsule()
                                                )
                                        }
                                    }
                                }
                            }
                        }

                        HStack(spacing: 12) {
                            Text("Cor:")
                                .font(.caption.weight(.semibold))
                                .foregroundColor(ObsidianTheme.textSecondary)
                            ForEach(avatarPalette, id: \.self) { hex in
                                Circle()
                                    .fill(Color(argbHex: hex))
                                    .frame(width: 26, height: 26)
                                    .overlay(
                                        Circle().stroke(ObsidianTheme.textPrimary, lineWidth: selectedColorHex == hex ? 2.5 : 0)
                                    )
                                    .onTapGesture { selectedColorHex = hex }
                            }
                            Spacer()
                        }
                    }

                    if let error = viewModel.authError {
                        Text(error)
                            .font(.caption.weight(.medium))
                            .foregroundColor(ObsidianTheme.crimson)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }

                    Button {
                        if isRegisterMode {
                            viewModel.register(
                                name: name,
                                email: email,
                                password: password,
                                avatarColorHex: selectedColorHex,
                                favoriteLeague: selectedLeague
                            )
                        } else {
                            viewModel.login(email: email, password: password)
                        }
                    } label: {
                        Text(isRegisterMode ? "Criar Conta e Entrar" : "Entrar no Bolão")
                            .font(.headline)
                            .foregroundColor(ObsidianTheme.onAccent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(Color.white, in: Capsule())
                    }
                }
                .padding(18)
                .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
            }
            .padding(.horizontal, 20)
        }
    }
}

// MARK: - Bolão Matches View

private struct BolaoMatchesView: View {
    @EnvironmentObject private var viewModel: BolaoViewModel
    @State private var compareMatch: Match?

    private var emptyMessage: String {
        guard viewModel.selectedDayFilter == .past else { return "Nenhum jogo encontrado para este filtro." }
        if viewModel.isLoadingPastMatches { return "Carregando os últimos 7 dias…" }
        if viewModel.pastMatches == nil { return "Não deu para carregar os jogos anteriores (sem conexão com a ESPN)." }
        return "Nenhum palpite seu em jogos dos últimos 7 dias."
    }

    private var filteredMatches: [Match] {
        let base: [Match]
        switch viewModel.selectedDayFilter {
        case .past:
            base = pastPredictionHistory(viewModel.pastMatches ?? [], predictions: viewModel.predictions)
        case .today:
            base = viewModel.matches
        case .tomorrow:
            base = viewModel.upcomingMatches.filter { $0.dayOffset == 1 }
        case .upcoming:
            base = viewModel.upcomingMatches.filter { $0.dayOffset >= 2 }
        }
        if let league = viewModel.selectedLeague {
            return base.filter { $0.league == league }
        }
        return base
    }

    private var pendingCount: Int {
        filteredMatches.filter { !isPredictionLocked(match: $0) && viewModel.predictions[$0.id] == nil }.count
    }

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 14) {
                if !viewModel.pendingVaultResults.isEmpty {
                    RoundVaultTriggerCard(pendingResults: viewModel.pendingVaultResults) {
                        viewModel.openRoundVault()
                    }
                }

                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Palpites • \(viewModel.currentWeekLabel)")
                            .font(.title3.bold())
                            .foregroundColor(ObsidianTheme.textPrimary)
                        Text("10 pts cravada • 7 pts saldo • 5 pts vencedor")
                            .font(.caption2)
                            .foregroundColor(ObsidianTheme.textSecondary)
                    }
                    Spacer()
                    if pendingCount > 0 {
                        Text("Faltam \(pendingCount)")
                            .font(.caption2.weight(.bold).monospacedDigit())
                            // sobre o dourado do selo: escuro nos temas claros (#92400E) pede branco, amarelo pede preto
                            .foregroundColor(ObsidianTheme.onAccent)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(ObsidianTheme.gold, in: Capsule())
                    }
                }

                Picker("Dia", selection: $viewModel.selectedDayFilter) {
                    ForEach(MatchDayFilter.allCases) { filter in
                        Text(filter.label).tag(filter)
                    }
                }
                .pickerStyle(.segmented)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        LeagueChip(
                            title: "Todas",
                            accent: ObsidianTheme.brandFill,
                            selectedText: ObsidianTheme.onBrandFill,
                            isSelected: viewModel.selectedLeague == nil
                        ) {
                            viewModel.selectedLeague = nil
                        }
                        ForEach(League.allCases) { league in
                            LeagueChip(
                                title: league.shortName,
                                accent: league.accentColor,
                                isSelected: viewModel.selectedLeague == league
                            ) {
                                viewModel.selectedLeague = league
                            }
                        }
                    }
                }

                if filteredMatches.isEmpty {
                    VStack(spacing: 8) {
                        Image(systemName: "sportscourt")
                            .font(.title)
                            .foregroundColor(ObsidianTheme.textSecondary)
                        Text(emptyMessage)
                            .font(.subheadline)
                            .foregroundColor(ObsidianTheme.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 40)
                    .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
                } else {
                    ForEach(filteredMatches) { match in
                        let table = match.league.isRoundRobin && viewModel.liveStandingLeagues.contains(match.league)
                            ? (viewModel.standingsByLeague[match.league] ?? []) : []
                        MatchBentoCard(
                            match: match,
                            oracle: viewModel.oracle(for: match),
                            accent: viewModel.selectedTheme.accentColor,
                            homeStanding: table.row(for: match.homeTeam),
                            awayStanding: table.row(for: match.awayTeam),
                            savedPrediction: viewModel.predictions[match.id],
                            isGolden: match.id == viewModel.goldenMatchId,
                            onSave: { h, a in
                                viewModel.savePrediction(matchId: match.id, homeScore: h, awayScore: a)
                            },
                            onToggleJoker: {
                                viewModel.toggleJoker(matchId: match.id)
                            },
                            onCompare: {
                                compareMatch = match
                            },
                            onSendLiveReaction: { emoji in
                                viewModel.sendLiveReaction(emoji)
                            }
                        )
                    }
                }
            }
            .background(BandScrollReader())
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 106)
        }
        .coordinateSpace(name: BandScroll.space)
        .refreshable {
            await viewModel.refreshLiveData()
        }
        .sheet(item: $compareMatch) { match in
            CompareFriendsSheet(match: match)
                .environmentObject(viewModel)
        }
    }
}

private struct MatchBentoCard: View {
    let match: Match
    let oracle: MatchOracle
    let accent: Color
    let homeStanding: StandingRow?
    let awayStanding: StandingRow?
    let savedPrediction: Prediction?
    let isGolden: Bool
    let onSave: (Int, Int) -> Void
    let onToggleJoker: () -> Void
    let onCompare: () -> Void
    let onSendLiveReaction: (String) -> Void

    @State private var draftHome: Int = 0
    @State private var draftAway: Int = 0

    private var isLocked: Bool { isPredictionLocked(match: match) }
    private var isSavedUnchanged: Bool {
        guard let saved = savedPrediction else { return false }
        return saved.homeScore == draftHome && saved.awayScore == draftAway
    }
    private var earnedPoints: Int {
        let base = calculatePredictionPoints(match: match, prediction: savedPrediction)
        let golden = (isGolden && base > 0) ? 5 : 0
        return base + golden
    }
    private var liveThermometerText: String? {
        computeLiveGoalThermometer(match: match, prediction: savedPrediction)
    }

    var body: some View {
        VStack(spacing: 12) {
            if isGolden {
                HStack(spacing: 6) {
                    Text("★ JOGO DE OURO (+5 pts)")
                        .font(.caption2.weight(.bold))
                        .foregroundColor(.black)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(ObsidianTheme.gold, in: Capsule())
                    Spacer()
                }
            }
            HStack {
                Text(match.league.badgeTag)
                    .font(.caption2.weight(.bold))
                    .foregroundColor(.black)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(match.league.accentColor, in: Capsule())

                Text("\(match.dateLabel) • \(match.kickoffTime)")
                    .font(.caption2.monospacedDigit())
                    .foregroundColor(ObsidianTheme.textSecondary)

                Spacer()

                if match.isLiveNow {
                    Text(match.status == .halftime ? "INTERVALO" : "AO VIVO \(match.minute)'")
                        .font(.caption2.weight(.bold).monospacedDigit())
                        .foregroundColor(ObsidianTheme.crimson)
                } else if match.status == .finished {
                    // Nos anteriores, de qual dia é (como no Android).
                    Text(match.dayOffset < 0 ? "ENCERRADO · \(match.dateLabel)" : "ENCERRADO")
                        .font(.caption2.weight(.bold))
                        .foregroundColor(ObsidianTheme.textSecondary)
                } else {
                    Text("ABERTO")
                        .font(.caption2.weight(.bold))
                        .foregroundColor(ObsidianTheme.emerald) // status, não a cor do clube (vermelho leria "ao vivo")
                }
            }

            HStack(spacing: 10) {
                TeamColumn(team: match.homeTeam, standing: homeStanding)
                VStack(spacing: 4) {
                    if match.status == .scheduled {
                        Text("VS")
                            .font(.headline.bold())
                            .foregroundColor(ObsidianTheme.textSecondary)
                    } else {
                        Text("\(match.homeScore) - \(match.awayScore)")
                            .font(.title2.bold().monospacedDigit())
                            .foregroundColor(ObsidianTheme.textPrimary)
                    }
                    if earnedPoints > 0 {
                        Text("+\(earnedPoints) pts")
                            .font(.caption2.weight(.bold).monospacedDigit())
                            .foregroundColor(ObsidianTheme.gold)
                    }
                }
                .frame(minWidth: 68)
                TeamColumn(team: match.awayTeam, standing: awayStanding)
            }

            // 3-Segment Match Oracle Probability Pill
            MatchOraclePill(
                oracle: oracle,
                homeTag: match.homeTeam.shortName,
                awayTag: match.awayTeam.shortName,
                accent: accent
            )

            // Live Goal Thermometer ("Falta 1 Gol!") + Floating Reactions Bar
            if match.isLiveNow {
                if let thermo = liveThermometerText {
                    HStack(spacing: 6) {
                        Text(thermo)
                            .font(.caption2.weight(.bold))
                            .foregroundColor(ObsidianTheme.gold)
                        Spacer()
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(ObsidianTheme.gold.opacity(0.14), in: RoundedRectangle(cornerRadius: 10))
                }

                HStack(spacing: 8) {
                    ForEach([("⚽", "gol"), ("🔥", "fogo"), ("🤡", "palhaçada"), ("📺 VAR", "pede o VAR")], id: \.0) { emoji, meaning in
                        Button {
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            onSendLiveReaction(emoji)
                        } label: {
                            Text(emoji)
                                .font(.caption.weight(.bold))
                                .foregroundColor(ObsidianTheme.textPrimary)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(ObsidianTheme.surfaceElevated, in: Capsule())
                                .overlay(Capsule().stroke(ObsidianTheme.border, lineWidth: 1))
                                .frame(minWidth: 44, minHeight: 44)
                                .contentShape(Rectangle())
                        }
                        .accessibilityLabel("Reagir: \(meaning)")
                    }
                    Spacer()
                }
            }

            // Double-Nested Prediction Stage
            VStack(spacing: 10) {
                HStack(spacing: 16) {
                    ScoreStepper(value: $draftHome, team: match.homeTeam.shortName, disabled: isLocked)
                    Text("x")
                        .font(.subheadline.bold())
                        .foregroundColor(ObsidianTheme.textSecondary)
                    ScoreStepper(value: $draftAway, team: match.awayTeam.shortName, disabled: isLocked)
                }

                HStack(spacing: 8) {
                    if isLocked {
                        Label("Travado", systemImage: "lock.fill")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(ObsidianTheme.textSecondary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(ObsidianTheme.surface, in: Capsule())
                    } else {
                        Button {
                            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            onToggleJoker()
                        } label: {
                            let isJoker = savedPrediction?.isJoker ?? false
                            Text("★ Coringa 2x")
                                .font(.caption.weight(.bold))
                                .foregroundColor(isJoker ? ObsidianTheme.onAccent : ObsidianTheme.gold)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(
                                    isJoker ? ObsidianTheme.gold : ObsidianTheme.surface,
                                    in: Capsule()
                                )
                                .overlay(Capsule().stroke(ObsidianTheme.gold.opacity(0.5), lineWidth: 1))
                        }
                        .accessibilityLabel("Coringa 2x")
                        .accessibilityValue((savedPrediction?.isJoker ?? false) ? "ativado" : "desativado")

                        Button {
                            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            onSave(draftHome, draftAway)
                        } label: {
                            Text(isSavedUnchanged ? "Salvo ✓" : "Salvar")
                                .font(.caption.weight(.bold))
                                .foregroundColor(isSavedUnchanged ? ObsidianTheme.textSecondary : ObsidianTheme.onBrandFill)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 7)
                                .background(
                                    isSavedUnchanged ? ObsidianTheme.surface : ObsidianTheme.brandFill,
                                    in: Capsule()
                                )
                        }
                        .disabled(isSavedUnchanged)
                    }

                    Spacer()

                    Button {
                        onCompare()
                    } label: {
                        Label("Amigos", systemImage: "person.2.fill")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(ObsidianTheme.textPrimary)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(ObsidianTheme.surface, in: Capsule())
                    }
                }
            }
            .padding(12)
            .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 14))
        }
        .padding(14)
        .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
        .overlay(
            RoundedRectangle(cornerRadius: 22)
                .stroke(isGolden ? ObsidianTheme.gold.opacity(0.65) : ObsidianTheme.border, lineWidth: isGolden ? 1.5 : 1)
        )
        .onAppear {
            if let saved = savedPrediction {
                draftHome = saved.homeScore
                draftAway = saved.awayScore
            }
        }
        .onChange(of: savedPrediction) { newValue in
            if let saved = newValue {
                draftHome = saved.homeScore
                draftAway = saved.awayScore
            }
        }
    }
}

private struct MatchOraclePill: View {
    let oracle: MatchOracle
    let homeTag: String
    let awayTag: String
    let accent: Color

    var body: some View {
        VStack(spacing: 5) {
            HStack(spacing: 6) {
                Text("ORÁCULO")
                    .font(.system(size: 9, weight: .bold))
                    .foregroundColor(ObsidianTheme.brandText)
                Spacer()
                Text("\(homeTag) \(oracle.homeWinPct)%  •  E \(oracle.drawPct)%  •  \(awayTag) \(oracle.awayWinPct)%")
                    .font(.system(size: 10, weight: .semibold).monospacedDigit())
                    .foregroundColor(ObsidianTheme.textSecondary)
            }

            GeometryReader { geo in
                let totalW = max(geo.size.width - 4, 1)
                let hW = totalW * CGFloat(oracle.homeWinPct) / 100.0
                let dW = totalW * CGFloat(oracle.drawPct) / 100.0
                let aW = max(0, totalW - hW - dW)
                HStack(spacing: 2) {
                    RoundedRectangle(cornerRadius: 3)
                        .fill(accent)
                        .frame(width: hW, height: 4)
                    RoundedRectangle(cornerRadius: 3)
                        .fill(ObsidianTheme.textSecondary.opacity(0.45))
                        .frame(width: dW, height: 4)
                    RoundedRectangle(cornerRadius: 3)
                        .fill(Color(rgbHex: 0x38BDF8))
                        .frame(width: aW, height: 4)
                }
            }
            .frame(height: 4)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 7)
        .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 10))
    }
}

private struct TeamColumn: View {
    let team: TeamInfo
    var standing: StandingRow? = nil

    var body: some View {
        VStack(spacing: 6) {
            TeamCrestView(logoUrl: team.logoUrl, shortName: team.shortName, colorHex: team.colorHex, size: 38)
            Text(team.name)
                .font(.caption.weight(.semibold))
                .foregroundColor(ObsidianTheme.textPrimary)
                .lineLimit(1)
            if let standing {
                Text("\(standing.position)º · \(standing.points) pts")
                    .font(.caption2.weight(.bold).monospacedDigit())
                    .foregroundColor(ObsidianTheme.textSecondary)
                    .lineLimit(1)
                    .accessibilityLabel("\(standing.position)º lugar, \(standing.points) pontos")
            }
        }
        .frame(maxWidth: .infinity)
    }
}

private struct ScoreStepper: View {
    @Binding var value: Int
    let team: String
    let disabled: Bool

    var body: some View {
        // Espaço 0: o toque de 44 pt já deixa 8 pt entre o círculo de 28 e o número, como antes
        HStack(spacing: 0) {
            Button {
                if value > 0 {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    value -= 1
                }
            } label: {
                Image(systemName: "minus")
                    .font(.caption.bold())
                    .foregroundColor(disabled ? ObsidianTheme.textSecondary : ObsidianTheme.textPrimary)
                    .frame(width: 28, height: 28)
                    .background(ObsidianTheme.surface, in: Circle())
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Diminuir \(team)")
            .accessibilityValue("\(value)")
            .disabled(disabled)

            Text("\(value)")
                .font(.headline.monospacedDigit())
                .foregroundColor(ObsidianTheme.textPrimary)
                .frame(minWidth: 22)

            Button {
                if value < 15 {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    value += 1
                }
            } label: {
                Image(systemName: "plus")
                    .font(.caption.bold())
                    .foregroundColor(disabled ? ObsidianTheme.textSecondary : ObsidianTheme.textPrimary)
                    .frame(width: 28, height: 28)
                    .background(ObsidianTheme.surface, in: Circle())
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Aumentar \(team)")
            .accessibilityValue("\(value)")
            .disabled(disabled)
        }
    }
}

private struct CompareFriendsSheet: View {
    @EnvironmentObject private var viewModel: BolaoViewModel
    let match: Match

    var body: some View {
        NavigationStack {
            List {
                ForEach(viewModel.friends) { friend in
                    let pred = friend.predictions[match.id]
                    let pts = calculatePredictionPoints(match: match, prediction: pred)
                    HStack {
                        UserAvatarView(
                            name: friend.name,
                            colorHex: friend.avatarColorHex,
                            photoPath: friend.avatarImagePath,
                            photoBase64: friend.avatarPhotoBase64,
                            frameId: friend.equippedFrameId,
                            size: 36
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                Text(friend.name)
                                    .font(.subheadline.weight(.semibold))
                                if let title = friend.equippedTitle {
                                    Text(title)
                                        .font(.caption2.bold())
                                        .foregroundColor(ObsidianTheme.emerald)
                                }
                            }
                            if let p = pred {
                                Text("Palpite: \(p.homeScore) x \(p.awayScore)\(p.isJoker ? " ★2x" : "")")
                                    .font(.caption)
                                    .foregroundColor(ObsidianTheme.textSecondary)
                            } else {
                                Text("Sem palpite")
                                    .font(.caption)
                                    .foregroundColor(ObsidianTheme.textSecondary)
                            }
                        }
                        Spacer()
                        if pts >= 10 {
                            Text("CRAVOU! +\(pts)")
                                .font(.caption2.bold())
                                .foregroundColor(ObsidianTheme.onAccent)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(ObsidianTheme.gold, in: Capsule())
                        } else if pts > 0 {
                            Text("+\(pts) pts")
                                .font(.caption.bold())
                                .foregroundColor(ObsidianTheme.emerald)
                        }
                    }
                    .listRowBackground(ObsidianTheme.surface)
                }
            }
            .scrollContentBackground(.hidden)
            .background(ObsidianTheme.background)
            .navigationTitle("\(match.homeTeam.shortName) x \(match.awayTeam.shortName)")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}

// MARK: - Standings View

private struct StandingsView: View {
    @EnvironmentObject private var viewModel: BolaoViewModel

    private var rows: [StandingRow] {
        viewModel.standingsByLeague[viewModel.selectedStandingsLeague] ?? []
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                Text("Tabelas & Classificação")
                    .font(.title3.bold())
                    .foregroundColor(ObsidianTheme.textPrimary)
                    .frame(maxWidth: .infinity, alignment: .leading)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(League.allCases) { league in
                            LeagueChip(
                                title: league.shortName,
                                accent: league.accentColor,
                                isSelected: viewModel.selectedStandingsLeague == league
                            ) {
                                viewModel.selectedStandingsLeague = league
                            }
                        }
                    }
                }

                VStack(spacing: 0) {
                    HStack {
                        Text("#").frame(width: 26, alignment: .leading)
                        Text("Time").frame(maxWidth: .infinity, alignment: .leading)
                        Text("P").frame(width: 30)
                        Text("J").frame(width: 26)
                        Text("V").frame(width: 26)
                        Text("SG").frame(width: 32)
                    }
                    .font(.caption2.bold())
                    .foregroundColor(ObsidianTheme.textSecondary)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)

                    Divider().background(ObsidianTheme.border)

                    ForEach(rows) { row in
                        HStack(spacing: 6) {
                            Text("\(row.position)")
                                .font(.caption.bold().monospacedDigit())
                                .foregroundColor(row.position <= 4 ? ObsidianTheme.brandText : ObsidianTheme.textSecondary)
                                .frame(width: 26, alignment: .leading)

                            TeamCrestView(logoUrl: row.logoUrl, shortName: row.shortName, colorHex: row.colorHex, size: 22)

                            Text(row.teamName)
                                .font(.caption.weight(.semibold))
                                .foregroundColor(ObsidianTheme.textPrimary)
                                .lineLimit(1)
                                .frame(maxWidth: .infinity, alignment: .leading)

                            Text("\(row.points)")
                                .font(.caption.bold().monospacedDigit())
                                .foregroundColor(ObsidianTheme.textPrimary)
                                .frame(width: 30)
                            Text("\(row.played)")
                                .font(.caption.monospacedDigit())
                                .foregroundColor(ObsidianTheme.textSecondary)
                                .frame(width: 26)
                            Text("\(row.won)")
                                .font(.caption.monospacedDigit())
                                .foregroundColor(ObsidianTheme.textSecondary)
                                .frame(width: 26)
                            Text("\(row.goalDifference)")
                                .font(.caption.monospacedDigit())
                                .foregroundColor(ObsidianTheme.textSecondary)
                                .frame(width: 32)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)

                        Divider().background(ObsidianTheme.border)
                    }
                }
                .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
            }
            .background(BandScrollReader())
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 106)
        }
        .coordinateSpace(name: BandScroll.space)
        .refreshable {
            await viewModel.refreshLiveData()
        }
    }
}

// MARK: - Chat Room View

private struct ChatRoomView: View {
    @EnvironmentObject private var viewModel: BolaoViewModel
    @State private var draftMessage = ""
    @State private var openedAtEnd = false

    private let quickReactions = [
        "⚽ GOLAÇO!",
        "🤡 ZIKOU!",
        "🔥 CRAVEI!",
        "👀 CHAMA O VAR!"
    ]

    var body: some View {
        VStack(spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Resenha da Sala")
                        .font(.title3.bold())
                        .foregroundColor(ObsidianTheme.textPrimary)
                    Text(viewModel.roomCode.isEmpty ? "Chat local (entre em uma sala para sincronizar)" : "Sala \(viewModel.roomCode) • Sincronizado")
                        .font(.caption2)
                        .foregroundColor(ObsidianTheme.textSecondary)
                }
                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)

            ScrollViewReader { proxy in
                ScrollView {
                    // VStack, não Lazy: são no máximo 100 mensagens, e o scrollTo da abertura precisa de
                    // todas já montadas para cair na última.
                    VStack(spacing: 10) {
                        if viewModel.chatMessages.isEmpty {
                            Text("Nenhuma mensagem ainda. Mande a primeira resenha!")
                                .font(.subheadline)
                                .foregroundColor(ObsidianTheme.textSecondary)
                                .padding(.top, 40)
                        } else {
                            ForEach(viewModel.chatMessages) { msg in
                                ChatBubbleRow(message: msg, failed: viewModel.chatFailedIds.contains(msg.id)) {
                                    viewModel.retryChatMessage(id: msg.id)
                                }
                                    .id(msg.id)
                            }
                        }
                    }
                    .background(BandScrollReader())
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                }
                .coordinateSpace(name: BandScroll.space)
                // Ao entrar no chat, abre na última mensagem (antes ficava no começo da conversa).
                .onAppear {
                    if let last = viewModel.chatMessages.last {
                        openedAtEnd = true
                        DispatchQueue.main.async { proxy.scrollTo(last.id, anchor: .bottom) }
                    }
                }
                // Contagem E última: com 100 mensagens a contagem para de mudar, e a última sozinha trava se
                // alguém com o relógio adiantado ficar "por último". Primeira carga vai ao fim sem animar.
                .onChange(of: "\(viewModel.chatMessages.count)|\(viewModel.chatMessages.last?.id ?? "")") { _ in
                    guard let last = viewModel.chatMessages.last else { return }
                    if openedAtEnd {
                        withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                    } else {
                        openedAtEnd = true
                        proxy.scrollTo(last.id, anchor: .bottom)
                    }
                }
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(quickReactions, id: \.self) { reaction in
                        Button {
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            viewModel.sendQuickReaction(reaction)
                        } label: {
                            Text(reaction)
                                .font(.caption.weight(.semibold))
                                .foregroundColor(ObsidianTheme.textPrimary)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(ObsidianTheme.surfaceElevated, in: Capsule())
                                .overlay(Capsule().stroke(ObsidianTheme.border, lineWidth: 1))
                        }
                    }
                }
                .padding(.horizontal, 16)
            }

            HStack(spacing: 10) {
                TextField("Mande uma mensagem...", text: $draftMessage)
                    .textFieldStyle(ObsidianTextFieldStyle())

                Button {
                    let text = draftMessage
                    draftMessage = ""
                    viewModel.sendChatMessage(text)
                } label: {
                    Image(systemName: "paperplane.fill")
                        .font(.headline)
                        .foregroundColor(ObsidianTheme.onBrandFill)
                        .padding(12)
                        .background(ObsidianTheme.brandFill, in: Circle())
                }
                .disabled(draftMessage.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 94)
        }
        .onAppear { viewModel.setChatScreenVisible(true) }
        .onDisappear { viewModel.setChatScreenVisible(false) }
    }
}

private struct ChatBubbleRow: View {
    let message: ChatMessage
    /// Não chegou à sala: aparece o aviso e o toque reenvia.
    var failed = false
    var onRetry: () -> Void = {}

    private var flairColor: Color {
        switch message.senderFlair {
        case "flair_vip": return ObsidianTheme.gold
        case "flair_golaco": return ObsidianTheme.emerald
        default: return message.isCurrentUser ? ObsidianTheme.emerald.opacity(0.22) : ObsidianTheme.surface
        }
    }

    private var isVipFlair: Bool {
        message.senderFlair == "flair_vip" || message.senderFlair == "flair_golaco"
    }

    var body: some View {
        HStack {
            if message.isCurrentUser { Spacer(minLength: 48) }

            VStack(alignment: message.isCurrentUser ? .trailing : .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(message.senderName)
                        .font(.caption2.bold())
                        // Nos temas claros a cor do avatar (verde, azul, âmbar...) some no fundo branco.
                        .foregroundColor(ObsidianTheme.isLight ? ObsidianTheme.textPrimary : Color(argbHex: message.senderAvatarColorHex))
                    if let title = message.senderTitle {
                        Text(title)
                            .font(.caption2.bold())
                            .foregroundColor(ObsidianTheme.onAccent)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(ObsidianTheme.gold, in: Capsule())
                    }
                }

                Text(message.text)
                    .font(.subheadline)
                    .foregroundColor(isVipFlair ? ObsidianTheme.onAccent : ObsidianTheme.textPrimary)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(flairColor, in: RoundedRectangle(cornerRadius: 16))
                    .overlay(
                        RoundedRectangle(cornerRadius: 16)
                            .stroke(ObsidianTheme.border, lineWidth: isVipFlair ? 0 : 1)
                    )
                if failed {
                    Label("não enviada · toque para reenviar", systemImage: "exclamationmark.circle")
                        .font(.caption2.bold())
                        .foregroundColor(.red)
                }
            }

            if !message.isCurrentUser { Spacer(minLength: 48) }
        }
        .contentShape(Rectangle())
        .onTapGesture { if failed { onRetry() } }
        .accessibilityAddTraits(failed ? .isButton : [])
    }
}

// MARK: - Shop & Daily Challenges View

private struct ShopAndChallengesView: View {
    @EnvironmentObject private var viewModel: BolaoViewModel

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 16) {
                if let user = viewModel.currentUser {
                    HStack(spacing: 14) {
                        UserAvatarView(
                            name: user.name,
                            colorHex: user.avatarColorHex,
                            photoPath: user.avatarImagePath,
                            photoBase64: nil,
                            frameId: viewModel.shopState.equippedFrameId,
                            size: 54
                        )
                        VStack(alignment: .leading, spacing: 4) {
                            HStack(spacing: 6) {
                                Text(user.name)
                                    .font(.headline)
                                    .foregroundColor(ObsidianTheme.textPrimary)
                                if let title = ShopCatalog.findById(viewModel.shopState.equippedTitleId)?.badgeText {
                                    Text(title)
                                        .font(.caption2.bold())
                                        .foregroundColor(ObsidianTheme.onAccent)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(ObsidianTheme.gold, in: Capsule())
                                }
                            }
                            Text("Saldo: \(viewModel.shopState.availablePoints) pts")
                                .font(.subheadline.bold().monospacedDigit())
                                .foregroundColor(ObsidianTheme.brandText)
                        }
                        Spacer()
                    }
                    .padding(16)
                    .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
                }

                if !viewModel.dailyChallenges.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Desafios Diários")
                            .font(.headline)
                            .foregroundColor(ObsidianTheme.textPrimary)

                        ForEach(viewModel.dailyChallenges) { challenge in
                            HStack(spacing: 12) {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(challenge.title)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundColor(ObsidianTheme.textPrimary)
                                    ProgressView(value: Double(challenge.progress), total: Double(challenge.target))
                                        .tint(ObsidianTheme.brandFill)
                                    Text("\(challenge.progress)/\(challenge.target) • +\(challenge.rewardPoints) pts")
                                        .font(.caption2.monospacedDigit())
                                        .foregroundColor(ObsidianTheme.textSecondary)
                                }

                                Button {
                                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                    viewModel.claimDailyChallenge(challenge.id)
                                } label: {
                                    Text(challenge.claimed ? "Resgatado ✓" : "Resgatar")
                                        .font(.caption.bold())
                                        .foregroundColor(challenge.isCompleted && !challenge.claimed ? ObsidianTheme.onAccent : ObsidianTheme.textSecondary)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(
                                            challenge.isCompleted && !challenge.claimed ? Color.white : ObsidianTheme.surface,
                                            in: Capsule()
                                        )
                                }
                                .disabled(!challenge.isCompleted || challenge.claimed)
                            }
                            .padding(12)
                            .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 14))
                        }
                    }
                    .padding(16)
                    .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
                }

                // Caixa Misteriosa por Mérito (3 cravadas ou 7 dias de streak)
                HStack(spacing: 12) {
                    Text("🎁")
                        .font(.title2)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Caixa Misteriosa")
                            .font(.subheadline.bold())
                            .foregroundColor(ObsidianTheme.textPrimary)
                        Text(viewModel.pendingLootBoxes > 0
                             ? "\(viewModel.pendingLootBoxes) caixa(s) pronta(s) para abrir!"
                             : "Ganhe 1 caixa a cada 3 cravadas ou 7 dias 🔥")
                            .font(.caption2)
                            .foregroundColor(ObsidianTheme.textSecondary)
                    }
                    Spacer()
                    Button {
                        UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
                        _ = viewModel.openMysteryLootBox()
                    } label: {
                        Text(viewModel.pendingLootBoxes > 0 ? "Abrir (\(viewModel.pendingLootBoxes))" : "Bloqueada")
                            .font(.caption.bold())
                            .foregroundColor(viewModel.pendingLootBoxes > 0 ? .black : ObsidianTheme.textSecondary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(
                                viewModel.pendingLootBoxes > 0 ? ObsidianTheme.gold : ObsidianTheme.surfaceElevated,
                                in: Capsule()
                            )
                    }
                    .disabled(viewModel.pendingLootBoxes == 0)
                }
                .padding(14)
                .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 20))
                .overlay(RoundedRectangle(cornerRadius: 20).stroke(ObsidianTheme.gold.opacity(0.45), lineWidth: 1))

                ForEach(ShopCategory.allCases, id: \.self) { category in
                    VStack(alignment: .leading, spacing: 10) {
                        Text(category.label)
                            .font(.headline)
                            .foregroundColor(ObsidianTheme.textPrimary)

                        ForEach(ShopCatalog.items.filter { $0.category == category }) { item in
                            let isConsumable = (item.id == "powerup_ice_shield")
                            let owned = !isConsumable && viewModel.shopState.ownedItemIds.contains(item.id)
                            let equipped = !isConsumable && (viewModel.shopState.equippedFrameId == item.id ||
                                viewModel.shopState.equippedTitleId == item.id ||
                                viewModel.shopState.equippedFlairId == item.id)

                            HStack(spacing: 12) {
                                Text(item.badgeText)
                                    .font(.caption2.bold())
                                    .foregroundColor(.black)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 5)
                                    .background(Color(argbHex: item.accentHex), in: Capsule())

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.name)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundColor(ObsidianTheme.textPrimary)
                                    Text(item.description)
                                        .font(.caption2)
                                        .foregroundColor(ObsidianTheme.textSecondary)
                                }

                                Spacer()

                                if item.isLootOnly && !owned {
                                    Text("Caixa 🔒")
                                        .font(.caption2.bold())
                                        .foregroundColor(ObsidianTheme.textSecondary)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(ObsidianTheme.surfaceElevated, in: Capsule())
                                } else {
                                    Button {
                                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                        if owned {
                                            viewModel.equipShopItem(item)
                                        } else {
                                            viewModel.purchaseShopItem(item)
                                        }
                                    } label: {
                                        let labelText: String = {
                                            if isConsumable {
                                                return "\(item.price) pts (🧊\(viewModel.streakState.iceShields))"
                                            }
                                            if equipped { return "Equipado ✓" }
                                            return owned ? "Equipar" : "\(item.price) pts"
                                        }()
                                        let shields = viewModel.streakState.iceShields
                                        Text(labelText)
                                            .accessibilityLabel(isConsumable ? "\(item.price) pts. Você tem \(shields) \(shields == 1 ? "escudo" : "escudos")" : labelText)
                                            .font(.caption.bold())
                                            .foregroundColor(equipped ? ObsidianTheme.textSecondary : ObsidianTheme.onAccent)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 7)
                                            .background(
                                                equipped ? ObsidianTheme.surfaceElevated : Color.white,
                                                in: Capsule()
                                            )
                                    }
                                    .disabled(equipped)
                                }
                            }
                            .padding(12)
                            .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 16))
                            .overlay(RoundedRectangle(cornerRadius: 16).stroke(ObsidianTheme.border, lineWidth: 1))
                        }
                    }
                }
            }
            .background(BandScrollReader())
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 106)
        }
        .coordinateSpace(name: BandScroll.space)
    }
}

// MARK: - Group, Weekly Podium, Room Sync, Club Themes & Notifications View

private struct GroupAndProfileView: View {
    @EnvironmentObject private var viewModel: BolaoViewModel
    @State private var roomInput = ""
    @State private var pinInput = ""
    @State private var selectedPhotoItem: PhotosPickerItem?

    private var sortedFriends: [FriendBolao] {
        viewModel.friends.sorted {
            viewModel.rankingPoints(for: $0) > viewModel.rankingPoints(for: $1)
        }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                if let user = viewModel.currentUser {
                    // Profile + PhotosPicker
                    HStack(spacing: 14) {
                        UserAvatarView(
                            name: user.name,
                            colorHex: user.avatarColorHex,
                            photoPath: user.avatarImagePath,
                            photoBase64: nil,
                            frameId: viewModel.shopState.equippedFrameId,
                            size: 56
                        )
                        VStack(alignment: .leading, spacing: 4) {
                            Text(user.name)
                                .font(.headline)
                                .foregroundColor(ObsidianTheme.textPrimary)
                            Text("\(user.email) • \(user.favoriteLeague.shortName)")
                                .font(.caption)
                                .foregroundColor(ObsidianTheme.textSecondary)

                            PhotosPicker(selection: $selectedPhotoItem, matching: .images) {
                                Label("Trocar Foto", systemImage: "photo.on.rectangle")
                                    .font(.caption.weight(.semibold))
                                    .foregroundColor(ObsidianTheme.brandText)
                            }
                        }
                        Spacer()
                        Button {
                            viewModel.logout()
                        } label: {
                            Image(systemName: "rectangle.portrait.and.arrow.right")
                                .foregroundColor(ObsidianTheme.crimson)
                                .padding(8)
                                .background(ObsidianTheme.surfaceElevated, in: Circle())
                        }
                    }
                    .padding(16)
                    .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
                    .onChange(of: selectedPhotoItem) { newItem in
                        // A conta é a de quem escolheu: a foto do iCloud pode levar segundos para baixar, e nesse tempo
                        // dá para sair e outra pessoa entrar.
                        guard let newItem, let userId = viewModel.currentUser?.id else { return }
                        Task {
                            if let data = try? await newItem.loadTransferable(type: Data.self) {
                                viewModel.saveAvatarPhoto(data: data, userId: userId)
                            }
                        }
                    }

                    // 4-Stat Telemetry Bento Row
                    HStack(spacing: 8) {
                        StatTile(title: "Cravadas", value: "\(viewModel.userStats.exactHits)", accent: ObsidianTheme.brandText)
                        StatTile(title: "Acerto", value: "\(viewModel.userStats.accuracyPercent)%", accent: ObsidianTheme.brandText)
                        StatTile(title: "Seq 🔥", value: "\(viewModel.userStats.currentStreak)", accent: ObsidianTheme.brandText)
                        StatTile(title: "Semana", value: "\(viewModel.weeklyPoints)", accent: ObsidianTheme.gold)
                    }
                }

                // Tema do clube: o ativo e o atalho para os 68 (a escolha fica em Configurações > Temas dos Clubes,
                // fora do .id do tema; uma janela aberta daqui seria recriada a cada troca).
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    viewModel.showSettings = true
                } label: {
                    HStack(spacing: 12) {
                        Circle()
                            .fill(viewModel.selectedTheme.accentColor)
                            .frame(width: 14, height: 14)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Tema do Clube")
                                .font(.headline)
                                .foregroundColor(ObsidianTheme.textPrimary)
                            Text(viewModel.selectedTheme.name)
                                .font(.caption)
                                .foregroundColor(ObsidianTheme.textSecondary)
                        }
                        Spacer()
                        Text("Trocar")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(ObsidianTheme.textSecondary)
                        Image(systemName: "chevron.right")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(ObsidianTheme.textSecondary)
                    }
                    .padding(16)
                    .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityHint("Abre a escolha entre os 68 temas de clube")

                // Room Sync + Optional PIN Card
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Sala dos Amigos")
                            .font(.headline)
                            .foregroundColor(ObsidianTheme.textPrimary)
                        Spacer()
                        Text(viewModel.currentWeekLabel)
                            .font(.caption2.bold())
                            .foregroundColor(ObsidianTheme.gold)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(ObsidianTheme.surfaceElevated, in: Capsule())
                    }

                    HStack(spacing: 8) {
                        TextField("Código da sala (ex: VEI-ABCD)", text: $roomInput)
                            .textInputAutocapitalization(.characters)
                            .autocorrectionDisabled()
                            .textFieldStyle(ObsidianTextFieldStyle())

                        Button {
                            if let clip = UIPasteboard.general.string {
                                roomInput = clip.uppercased()
                            }
                        } label: {
                            Image(systemName: "doc.on.clipboard")
                                .foregroundColor(ObsidianTheme.textPrimary)
                                .padding(10)
                                .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 10))
                        }
                    }

                    TextField("PIN da sala (opcional • X-Room-Pin)", text: $pinInput)
                        .autocorrectionDisabled()
                        .textFieldStyle(ObsidianTextFieldStyle())

                    HStack(spacing: 8) {
                        Button {
                            viewModel.joinOrCreateRoom(roomInput, pin: pinInput)
                        } label: {
                            Text("Entrar na Sala")
                                .font(.caption.bold())
                                .foregroundColor(ObsidianTheme.onAccent)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(Color.white, in: Capsule())
                        }

                        Button {
                            viewModel.updateRoomPin(pinInput)
                            viewModel.createNewRoom()
                            roomInput = viewModel.roomCode
                        } label: {
                            Text("Criar Nova")
                                .font(.caption.bold())
                                .foregroundColor(ObsidianTheme.textPrimary)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(ObsidianTheme.surfaceElevated, in: Capsule())
                        }
                    }

                    if !viewModel.roomCode.isEmpty {
                        HStack {
                            Text("Sala ativa: \(viewModel.roomCode)")
                                .font(.caption.bold())
                                .foregroundColor(ObsidianTheme.brandText)
                            Spacer()
                            Button("Sincronizar") {
                                viewModel.updateRoomPin(pinInput)
                                Task { await viewModel.syncRoom() }
                            }
                            .font(.caption.bold())
                            .foregroundColor(ObsidianTheme.gold)
                            Button("Sair") {
                                viewModel.leaveRoom()
                            }
                            .font(.caption.bold())
                            .foregroundColor(ObsidianTheme.crimson)
                        }

                        if let shareURL = whatsappShareURL(roomCode: viewModel.roomCode) {
                            Link(destination: shareURL) {
                                Label("Convidar no WhatsApp", systemImage: "square.and.arrow.up")
                                    .font(.caption.bold())
                                    .foregroundColor(ObsidianTheme.onBrandFill)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 9)
                                    .background(ObsidianTheme.brandFill, in: Capsule())
                            }
                        }
                    }

                    if let status = viewModel.syncStatusText {
                        Text(status)
                            .font(.caption2)
                            .foregroundColor(ObsidianTheme.textSecondary)
                    }
                }
                .padding(16)
                .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
                .onAppear {
                    if roomInput.isEmpty { roomInput = viewModel.roomCode }
                    if pinInput.isEmpty { pinInput = viewModel.roomPin }
                }

                // Last Week Result Card (Archived on Monday ISO-Week Rollover)
                if let lastWeek = viewModel.lastWeekResult, !lastWeek.entries.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("Resultado da Semana Passada")
                                .font(.headline)
                                .foregroundColor(ObsidianTheme.textPrimary)
                            Spacer()
                            Text(lastWeek.weekLabel)
                                .font(.caption2.bold())
                                .foregroundColor(.black)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(ObsidianTheme.gold, in: Capsule())
                        }

                        ForEach(Array(lastWeek.entries.prefix(3).enumerated()), id: \.element.id) { idx, entry in
                            HStack(spacing: 10) {
                                Text(idx == 0 ? "🥇" : (idx == 1 ? "🥈" : "🥉"))
                                    .font(.headline)
                                UserAvatarView(
                                    name: entry.name,
                                    colorHex: entry.avatarColorHex,
                                    photoPath: nil,
                                    photoBase64: entry.avatarPhotoBase64,
                                    frameId: entry.equippedFrameId,
                                    size: 34
                                )
                                Text(entry.name)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundColor(ObsidianTheme.textPrimary)
                                    .lineLimit(1)
                                Spacer()
                                Text("\(entry.points) pts")
                                    .font(.subheadline.bold().monospacedDigit())
                                    .foregroundColor(ObsidianTheme.gold)
                            }
                            .padding(10)
                            .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    .padding(16)
                    .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.gold.opacity(0.35), lineWidth: 1))
                }

                // Top-3 Podium Bento Stage + Full Weekly Ranking Table (with Circular Profile Photos)
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Pódio & Ranking Semanal")
                            .font(.headline)
                            .foregroundColor(ObsidianTheme.textPrimary)
                        Spacer()
                        Text("Zera segunda")
                            .font(.caption2)
                            .foregroundColor(ObsidianTheme.textSecondary)
                    }

                    if sortedFriends.count >= 2 {
                        TopThreePodiumStage(
                            friends: Array(sortedFriends.prefix(3)),
                            pointsProvider: { viewModel.rankingPoints(for: $0) }
                        )
                    }

                    ForEach(Array(sortedFriends.enumerated()), id: \.element.id) { index, friend in
                        HStack(spacing: 12) {
                            Text("#\(index + 1)")
                                .font(.caption.bold().monospacedDigit())
                                .foregroundColor(index == 0 ? ObsidianTheme.gold : ObsidianTheme.textSecondary)
                                .frame(width: 26)

                            UserAvatarView(
                                name: friend.name,
                                colorHex: friend.avatarColorHex,
                                photoPath: friend.avatarImagePath,
                                photoBase64: friend.avatarPhotoBase64,
                                frameId: friend.equippedFrameId,
                                size: 38
                            )

                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 6) {
                                    Text(friend.name)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundColor(ObsidianTheme.textPrimary)
                                        .lineLimit(1)
                                    if let title = friend.equippedTitle {
                                        Text(title)
                                            .font(.caption2.bold())
                                            .foregroundColor(ObsidianTheme.onAccent)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(ObsidianTheme.gold, in: Capsule())
                                    }
                                }
                                Text(friend.subtitle)
                                    .font(.caption2)
                                    .foregroundColor(ObsidianTheme.textSecondary)
                            }

                            Spacer()

                            if let delta = viewModel.rankDeltas[friend.id], delta != 0 {
                                Text(delta > 0 ? "▲+\(delta)" : "▼\(delta)")
                                    .font(.caption2.bold().monospacedDigit())
                                    .foregroundColor(delta > 0 ? ObsidianTheme.emerald : ObsidianTheme.crimson)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(
                                        (delta > 0 ? ObsidianTheme.emerald : ObsidianTheme.crimson).opacity(0.14),
                                        in: Capsule()
                                    )
                            }

                            Text("\(viewModel.rankingPoints(for: friend)) pts")
                                .font(.subheadline.bold().monospacedDigit())
                                .foregroundColor(ObsidianTheme.brandText)
                        }
                        .padding(12)
                        .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 14))
                    }
                }
                .padding(16)
                .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))

                // Local Pre-Match Notifications (UNUserNotificationCenter)
                VStack(alignment: .leading, spacing: 10) {
                    Text("Alertas Pré-Jogo (15 min)")
                        .font(.headline)
                        .foregroundColor(ObsidianTheme.textPrimary)
                    Text("Receba lembrete local antes dos jogos travarem os palpites.")
                        .font(.caption2)
                        .foregroundColor(ObsidianTheme.textSecondary)

                    ForEach(League.allCases) { league in
                        Toggle(isOn: Binding(
                            get: { viewModel.notificationSettings.isEnabled(league) },
                            set: { viewModel.toggleLeagueNotification(league, enabled: $0) }
                        )) {
                            HStack(spacing: 8) {
                                Circle()
                                    .fill(league.accentColor)
                                    .frame(width: 8, height: 8)
                                Text(league.displayName)
                                    .font(.subheadline)
                                    .foregroundColor(ObsidianTheme.textPrimary)
                            }
                        }
                        .tint(ObsidianTheme.brandFill)
                    }
                }
                .padding(16)
                .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 22))
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(ObsidianTheme.border, lineWidth: 1))
            }
            .background(BandScrollReader())
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 106)
        }
        .coordinateSpace(name: BandScroll.space)
    }

    private func whatsappShareURL(roomCode: String) -> URL? {
        let msg = "Bora pro Bolão dos Véi! Entre na minha sala usando o código: \(roomCode)"
        guard let encoded = msg.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) else {
            return nil
        }
        return URL(string: "https://wa.me/?text=\(encoded)")
    }
}

private struct TopThreePodiumStage: View {
    let friends: [FriendBolao]
    let pointsProvider: (FriendBolao) -> Int

    var body: some View {
        HStack(alignment: .bottom, spacing: 10) {
            if friends.count > 1 {
                podiumSlot(friend: friends[1], medal: "🥈", rankLabel: "2º", height: 76, avatarSize: 44, ringColor: Color(rgbHex: 0xCBD5E1))
            }
            if let first = friends.first {
                podiumSlot(friend: first, medal: "🥇", rankLabel: "1º", height: 96, avatarSize: 54, ringColor: ObsidianTheme.gold)
            }
            if friends.count > 2 {
                podiumSlot(friend: friends[2], medal: "🥉", rankLabel: "3º", height: 64, avatarSize: 42, ringColor: Color(rgbHex: 0xD97706))
            }
        }
        .padding(12)
        .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 14))
    }

    private func podiumSlot(
        friend: FriendBolao,
        medal: String,
        rankLabel: String,
        height: CGFloat,
        avatarSize: CGFloat,
        ringColor: Color
    ) -> some View {
        VStack(spacing: 6) {
            Text(medal)
                .font(.title3)
            UserAvatarView(
                name: friend.name,
                colorHex: friend.avatarColorHex,
                photoPath: friend.avatarImagePath,
                photoBase64: friend.avatarPhotoBase64,
                frameId: friend.equippedFrameId,
                size: avatarSize
            )
            .overlay(Circle().stroke(ringColor, lineWidth: 2))

            Text(friend.name.replacingOccurrences(of: " (Você)", with: ""))
                .font(.caption2.weight(.semibold))
                .foregroundColor(ObsidianTheme.textPrimary)
                .lineLimit(1)

            VStack(spacing: 2) {
                Text(rankLabel)
                    .font(.caption2.bold())
                    .foregroundColor(ringColor)
                Text("\(pointsProvider(friend)) pts")
                    .font(.caption.bold().monospacedDigit())
                    .foregroundColor(ObsidianTheme.textPrimary)
            }
            .frame(maxWidth: .infinity)
            .frame(height: height * 0.52)
            .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(ringColor.opacity(0.35), lineWidth: 1))
        }
        .frame(maxWidth: .infinity)
    }
}

// MARK: - Shared UI Components

private struct LeagueChip: View {
    let title: String
    let accent: Color
    /// Texto do chip selecionado: preto sobre a cor da liga; o chip "Todas" usa o verde do tema e passa onAccent.
    var selectedText: Color = .black
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.caption.weight(.semibold))
                .foregroundColor(isSelected ? selectedText : ObsidianTheme.textPrimary)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(isSelected ? accent : ObsidianTheme.surface, in: Capsule())
                .overlay(Capsule().stroke(ObsidianTheme.border, lineWidth: isSelected ? 0 : 1))
        }
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

private struct StatTile: View {
    let title: String
    let value: String
    let accent: Color

    var body: some View {
        VStack(spacing: 4) {
            Text(value)
                .font(.headline.bold().monospacedDigit())
                .foregroundColor(accent)
            Text(title)
                .font(.caption2)
                .foregroundColor(ObsidianTheme.textSecondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 12)
        .background(ObsidianTheme.surface, in: RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(ObsidianTheme.border, lineWidth: 1))
    }
}

private struct TeamCrestView: View {
    let logoUrl: String
    let shortName: String
    let colorHex: UInt64
    let size: CGFloat

    var body: some View {
        if !logoUrl.isEmpty {
            CachedAsyncImage(urlString: logoUrl, size: size) {
                fallbackBadge
            }
        } else {
            fallbackBadge
        }
    }

    private var fallbackBadge: some View {
        Circle()
            .fill(Color(argbHex: colorHex))
            .frame(width: size, height: size)
            .overlay(
                Text(shortName)
                    .font(.system(size: size * 0.3, weight: .bold))
                    .foregroundColor(.white)
            )
    }
}

private struct UserAvatarView: View {
    let name: String
    let colorHex: UInt64
    let photoPath: String?
    let photoBase64: String?
    let frameId: String?
    let size: CGFloat

    private var frameColor: Color? {
        ShopCatalog.findById(frameId).map { Color(argbHex: $0.accentHex) }
    }

    private var resolvedImage: UIImage? {
        // Caminho montado na pasta atual do app: o absoluto guardado muda quando o app atualiza e a foto sumia
        if let url = AppRepository.avatarFileURL(photoPath), let localImg = UIImage(contentsOfFile: url.path) {
            return localImg
        }
        if let base64 = photoBase64, !base64.isEmpty {
            return CrestImageCache.shared.decodedBase64Image(base64)
        }
        return nil
    }

    var body: some View {
        Group {
            if let uiImage = resolvedImage {
                Image(uiImage: uiImage)
                    .resizable()
                    .scaledToFill()
            } else {
                Circle()
                    .fill(Color(argbHex: colorHex))
                    .overlay(
                        Text(String(name.prefix(1)).uppercased())
                            .font(.system(size: size * 0.42, weight: .bold))
                            .foregroundColor(.white)
                    )
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(
            Circle().stroke(frameColor ?? .clear, lineWidth: frameColor != nil ? 3 : 0)
        )
    }
}

private struct ObsidianTextFieldStyle: TextFieldStyle {
    func _body(configuration: TextField<Self._Label>) -> some View {
        configuration
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(ObsidianTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(ObsidianTheme.border, lineWidth: 1))
            .foregroundColor(ObsidianTheme.textPrimary)
    }
}

// MARK: - GitHub Releases Auto-Update Modal (iOS)

private struct UpdateAvailableModal: View {
    let update: AppUpdateInfo
    let onDismiss: () -> Void
    @Environment(\.openURL) private var openURL

    var body: some View {
        ZStack {
            Color.black.opacity(0.72)
                .ignoresSafeArea()
                .onTapGesture { onDismiss() }

            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 8) {
                    Text("v\(update.latestVersion)")
                        .font(.caption2.monospaced().bold())
                        .foregroundColor(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(Color(rgbHex: 0x0E1015), in: Capsule())
                        .overlay(Capsule().stroke(Color.white.opacity(0.14), lineWidth: 1))

                    HStack(spacing: 5) {
                        Circle()
                            .fill(Color(rgbHex: 0x22C55E))
                            .frame(width: 7, height: 7)
                        Text("Nova versão")
                            .font(.caption2.bold())
                            .foregroundColor(Color(rgbHex: 0x22C55E))
                    }
                    Spacer()
                    Text(update.fileSizeLabel)
                        .font(.caption2.monospaced())
                        .foregroundColor(ObsidianTheme.textSecondary)
                }

                Text("Atualização disponível")
                    .font(.title3.bold())
                    .foregroundColor(.white)

                ScrollView {
                    Text(update.releaseNotes)
                        .font(.caption)
                        .foregroundColor(Color(rgbHex: 0xD4D4D8))
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .frame(maxHeight: 120)

                Text("No iPhone, a Apple exige instalar a nova versão via AltStore ou baixando o .ipa no Safari.")
                    .font(.caption2)
                    .foregroundColor(ObsidianTheme.textSecondary)

                VStack(spacing: 8) {
                    Button {
                        if !update.altStoreSourceUrl.isEmpty,
                           let encoded = update.altStoreSourceUrl.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
                           let altUrl = URL(string: "altstore://source?url=\(encoded)") {
                            openURL(altUrl)
                        } else if let pageUrl = URL(string: update.releasePageUrl) {
                            openURL(pageUrl)
                        }
                        onDismiss()
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.down.circle.fill")
                            Text("Atualizar pelo AltStore")
                                .fontWeight(.heavy)
                        }
                        .font(.subheadline)
                        .foregroundColor(Color(rgbHex: 0x09090B))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(Color.white, in: Capsule())
                    }

                    Button {
                        if let url = URL(string: update.ipaDownloadUrl) ?? URL(string: update.releasePageUrl) {
                            openURL(url)
                        }
                        onDismiss()
                    } label: {
                        Text("Baixar .ipa no Safari")
                            .font(.caption.bold())
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(Color.white.opacity(0.08), in: Capsule())
                            .overlay(Capsule().stroke(Color.white.opacity(0.14), lineWidth: 1))
                    }

                    Button("Agora não") {
                        onDismiss()
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundColor(ObsidianTheme.textSecondary)
                    .padding(.top, 2)
                }
            }
            .padding(22)
            .background(
                ZStack {
                    Color(rgbHex: 0x16181D)
                    RadialGradient(
                        colors: [Color(rgbHex: 0x38BDF8).opacity(0.20), Color(rgbHex: 0x22C55E).opacity(0.12), .clear],
                        center: .top,
                        startRadius: 10,
                        endRadius: 240
                    )
                }
            )
            .clipShape(RoundedRectangle(cornerRadius: 24))
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(Color.white.opacity(0.10), lineWidth: 1))
            .shadow(color: .black.opacity(0.65), radius: 24, y: 12)
            .padding(.horizontal, 24)
        }
    }
}

// MARK: - Cofre da Rodada ("Resgatar Pontos") (iOS)

private struct RoundVaultTriggerCard: View {
    let pendingResults: [VaultMatchResult]
    let onOpenVault: () -> Void

    private var totalPoints: Int {
        pendingResults.reduce(0) { $0 + $1.points }
    }

    var body: some View {
        Button(action: onOpenVault) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 10) {
                    Circle()
                        .fill(Color(rgbHex: 0xF59E0B).opacity(0.22))
                        .frame(width: 38, height: 38)
                        .overlay(
                            Image(systemName: "gift.fill")
                                .foregroundColor(ObsidianTheme.gold)
                                .font(.system(size: 17, weight: .bold))
                        )
                    VStack(alignment: .leading, spacing: 2) {
                        Text("COFRE DA RODADA PRONTO")
                            .font(.caption2.weight(.heavy))
                            .foregroundColor(ObsidianTheme.gold)
                        Text("\(pendingResults.count) jogo(s) encerrado(s) • +\(totalPoints) pts esperando")
                            .font(.footnote.bold())
                            .foregroundColor(ObsidianTheme.textPrimary)
                            .lineLimit(1)
                    }
                    Spacer()
                }

                HStack(spacing: 6) {
                    Image(systemName: "sparkles")
                    Text("Tocar para Resgatar Pontos")
                        .fontWeight(.heavy)
                }
                .font(.caption)
                .foregroundColor(ObsidianTheme.onBrandFill)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 11)
                .background(ObsidianTheme.brandFill, in: Capsule())
            }
            .padding(16)
            .background(
                LinearGradient(
                    colors: [Color(rgbHex: 0xF59E0B).opacity(0.14), ObsidianTheme.card],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                ),
                in: RoundedRectangle(cornerRadius: 22)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 22)
                    .stroke(Color(rgbHex: 0xF59E0B).opacity(0.55), lineWidth: 1.5)
            )
        }
        .buttonStyle(.plain)
    }
}

private struct RoundVaultRevealModal: View {
    let items: [VaultMatchResult]
    let shopBalance: Int
    let currentRank: Int
    let onConfirmClaim: () -> Void
    let onDismiss: () -> Void

    @State private var revealedCount: Int = 0

    private var allRevealed: Bool { revealedCount >= items.count }
    private var revealedPoints: Int {
        items.prefix(revealedCount).reduce(0) { $0 + $1.points }
    }

    var body: some View {
        ZStack {
            Color.black.opacity(0.76)
                .ignoresSafeArea()
                .onTapGesture { onDismiss() }

            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    HStack(spacing: 8) {
                        Image(systemName: "trophy.fill")
                            .foregroundColor(ObsidianTheme.gold)
                        Text("Cofre da Rodada")
                            .font(.title3.bold())
                            .foregroundColor(.white)
                    }
                    Spacer()
                    Text("+\(revealedPoints) PTS")
                        .font(.caption.monospaced().weight(.black))
                        .foregroundColor(Color(rgbHex: 0x22C55E))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 5)
                        .background(Color(rgbHex: 0x22C55E).opacity(0.16), in: Capsule())
                        .overlay(Capsule().stroke(Color(rgbHex: 0x22C55E).opacity(0.45), lineWidth: 1))
                        .contentTransition(.numericText())
                        .animation(.easeOut(duration: 0.25), value: revealedPoints)
                }

                ScrollView {
                    VStack(spacing: 8) {
                        ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                            if index < revealedCount {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("\(item.homeShort) \(item.homeScore) × \(item.awayScore) \(item.awayShort)")
                                            .font(.subheadline.bold())
                                            .foregroundColor(.white)
                                        Text("Seu palpite: \(item.predictedHome) × \(item.predictedAway)\(item.isJoker ? " • ★ Coringa 2x" : "")")
                                            .font(.caption2)
                                            .foregroundColor(ObsidianTheme.textSecondary)
                                    }
                                    Spacer()
                                    Text(item.points >= 10 ? "🎯 CRAVOU! +\(item.points)" : (item.points >= 7 ? "⚡ SALDO! +\(item.points)" : (item.points > 0 ? "✅ +\(item.points)" : "0 pts")))
                                        .font(.caption2.weight(.heavy))
                                        .foregroundColor(item.points >= 10 ? ObsidianTheme.gold : (item.points > 0 ? Color(rgbHex: 0x22C55E) : ObsidianTheme.textSecondary))
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 4)
                                        .background((item.points >= 10 ? Color(rgbHex: 0xF59E0B) : Color(rgbHex: 0x22C55E)).opacity(item.points > 0 ? 0.16 : 0.06), in: Capsule())
                                }
                                .padding(12)
                                .background(Color(rgbHex: 0x09090B), in: RoundedRectangle(cornerRadius: 14))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 14)
                                        .stroke(item.points >= 10 ? Color(rgbHex: 0xF59E0B).opacity(0.45) : ObsidianTheme.border, lineWidth: 1)
                                )
                                .transition(.scale(scale: 0.92).combined(with: .opacity))
                            }
                        }
                    }
                }
                .frame(maxHeight: 260)

                if allRevealed {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Saldo na Loja")
                                .font(.caption2)
                                .foregroundColor(ObsidianTheme.textSecondary)
                            Text("\(shopBalance) pts")
                                .font(.subheadline.monospaced().bold())
                                .foregroundColor(.white)
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 2) {
                            Text("Ranking na Sala")
                                .font(.caption2)
                                .foregroundColor(ObsidianTheme.textSecondary)
                            Text("#\(currentRank)")
                                .font(.subheadline.monospaced().weight(.black))
                                .foregroundColor(ObsidianTheme.gold)
                        }
                    }
                    .padding(12)
                    .background(Color(rgbHex: 0x0E1117), in: RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(ObsidianTheme.border, lineWidth: 1))
                }

                Button(action: onConfirmClaim) {
                    Text(allRevealed ? "Confirmar Resgate (+\(revealedPoints) pts)" : "Revelando resultados...")
                        .font(.subheadline.weight(.heavy))
                        .foregroundColor(Color(rgbHex: 0x09090B))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .background(Color.white, in: Capsule())
                }
                .disabled(!allRevealed)
            }
            .padding(20)
            .background(Color(rgbHex: 0x14151A), in: RoundedRectangle(cornerRadius: 24))
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(Color(rgbHex: 0xF59E0B).opacity(0.45), lineWidth: 1))
            .shadow(color: .black.opacity(0.65), radius: 24, y: 12)
            .padding(.horizontal, 20)
        }
        .task(id: items) {
            revealedCount = 0
            for (idx, item) in items.enumerated() {
                try? await Task.sleep(nanoseconds: 420_000_000)
                withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) {
                    revealedCount = idx + 1
                }
                if item.points >= 10 {
                    UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
                } else if item.points > 0 {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                }
            }
        }
    }
}

// MARK: - Mystery Loot Box Modal

private struct MysteryLootModal: View {
    let reward: LootBoxReward
    let onDismiss: () -> Void
    @State private var scale: CGFloat = 0.75

    var body: some View {
        ZStack {
            Color.black.opacity(0.78)
                .ignoresSafeArea()
                .onTapGesture { onDismiss() }

            VStack(spacing: 16) {
                Text(reward.unlockedItem != nil ? "✨" : "🎁")
                    .font(.system(size: 56))
                    .scaleEffect(scale)
                    .onAppear {
                        withAnimation(.spring(response: 0.45, dampingFraction: 0.6)) {
                            scale = 1.08
                        }
                    }

                Text(reward.title)
                    .font(.title3.bold())
                    .foregroundColor(.white)

                Text(reward.description)
                    .font(.subheadline)
                    .foregroundColor(ObsidianTheme.textSecondary)
                    .multilineTextAlignment(.center)

                if let item = reward.unlockedItem {
                    Text(item.badgeText)
                        .font(.caption.bold())
                        .foregroundColor(.black)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Color(argbHex: item.accentHex), in: Capsule())
                }

                Button(action: onDismiss) {
                    Text("Sensacional!")
                        .font(.subheadline.bold())
                        .foregroundColor(.black)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(ObsidianTheme.gold, in: Capsule())
                }
            }
            .padding(24)
            .background(Color(rgbHex: 0x14151A), in: RoundedRectangle(cornerRadius: 24))
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(ObsidianTheme.gold.opacity(0.55), lineWidth: 1.5))
            .padding(.horizontal, 28)
        }
    }
}

// MARK: - Weekly Podium Ceremony Modal (3 Slides + Confetti + 9:16 ShareLink)

private struct WeeklyCeremonyModal: View {
    let lastWeek: LastWeekResult
    let currentWeekLabel: String
    let onDismiss: () -> Void

    @State private var slideIndex = 0
    @State private var confettiDrop = false
    @State private var shareImage: UIImage?

    private var champion: WeeklyRankingEntry? { lastWeek.entries.first }

    var body: some View {
        ZStack {
            Color.black.opacity(0.84)
                .ignoresSafeArea()

            // Confetti particles
            GeometryReader { geo in
                ForEach(0..<14, id: \.self) { i in
                    Circle()
                        .fill([ObsidianTheme.gold, ObsidianTheme.emerald, Color(rgbHex: 0x38BDF8), ObsidianTheme.crimson][i % 4])
                        .frame(width: 8, height: 8)
                        .position(
                            x: CGFloat((i * 73 + 29) % max(Int(geo.size.width), 100)),
                            y: confettiDrop ? geo.size.height + 20 : -20
                        )
                        .animation(
                            .easeIn(duration: Double(2.0 + Double(i % 4) * 0.35)).repeatForever(autoreverses: false),
                            value: confettiDrop
                        )
                }
            }
            .allowsHitTesting(false)
            .onAppear {
                confettiDrop = true
                renderShareStoryImage()
            }

            VStack(spacing: 16) {
                HStack {
                    Text("CERIMÔNIA • \(lastWeek.weekLabel)")
                        .font(.caption2.bold())
                        .foregroundColor(ObsidianTheme.gold)
                    Spacer()
                    Button(action: onDismiss) {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title3)
                            .foregroundColor(ObsidianTheme.textSecondary)
                    }
                }

                TabView(selection: $slideIndex) {
                    // Slide 1: Campeão da Semana + 9:16 Share
                    VStack(spacing: 14) {
                        Text("🏆 Campeão da Semana")
                            .font(.title3.bold())
                            .foregroundColor(.white)
                        if let champ = champion {
                            UserAvatarView(
                                name: champ.name,
                                colorHex: champ.avatarColorHex,
                                photoPath: nil,
                                photoBase64: champ.avatarPhotoBase64,
                                frameId: champ.equippedFrameId,
                                size: 72
                            )
                            Text(champ.name)
                                .font(.headline)
                                .foregroundColor(ObsidianTheme.gold)
                            Text("\(champ.points) pontos • \(champ.exactHits) cravadas")
                                .font(.subheadline.monospacedDigit())
                                .foregroundColor(ObsidianTheme.textPrimary)
                        }
                        if let img = shareImage {
                            let swiftImg = Image(uiImage: img)
                            ShareLink(
                                item: swiftImg,
                                preview: SharePreview("Campeão \(lastWeek.weekLabel)", image: swiftImg)
                            ) {
                                Label("Compartilhar Story 9:16", systemImage: "square.and.arrow.up")
                                    .font(.caption.bold())
                                    .foregroundColor(.black)
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 9)
                                    .background(ObsidianTheme.gold, in: Capsule())
                            }
                        }
                    }
                    .tag(0)

                    // Slide 2: Melhor Cravada & Maior Virada
                    VStack(spacing: 12) {
                        Text("⚡ Destaques da Rodada")
                            .font(.title3.bold())
                            .foregroundColor(.white)
                        if let bestExact = lastWeek.entries.max(by: { $0.exactHits < $1.exactHits }) {
                            VStack(spacing: 4) {
                                Text("🎯 Rei da Cravada")
                                    .font(.caption.bold())
                                    .foregroundColor(ObsidianTheme.gold)
                                Text("\(bestExact.name) — \(bestExact.exactHits) cravada(s)")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundColor(.white)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity)
                            .background(Color(rgbHex: 0x09090B), in: RoundedRectangle(cornerRadius: 14))
                        }
                        if lastWeek.entries.count >= 2 {
                            let runner = lastWeek.entries[1]
                            VStack(spacing: 4) {
                                Text("🚀 Maior Virada / Vice")
                                    .font(.caption.bold())
                                    .foregroundColor(ObsidianTheme.emerald)
                                Text("\(runner.name) — \(runner.points) pts")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundColor(.white)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity)
                            .background(Color(rgbHex: 0x09090B), in: RoundedRectangle(cornerRadius: 14))
                        }
                    }
                    .tag(1)

                    // Slide 3: Nova semana valendo
                    VStack(spacing: 12) {
                        Text("🔥 \(currentWeekLabel) Valendo!")
                            .font(.title3.bold())
                            .foregroundColor(.white)
                        Text("O ranking zerou na segunda-feira. Faça seu primeiro palpite e garanta +5 pts bônus de largada!")
                            .font(.subheadline)
                            .foregroundColor(ObsidianTheme.textSecondary)
                            .multilineTextAlignment(.center)
                        Text("+5 PTS BÔNUS NO 1º PALPITE")
                            .font(.caption.bold())
                            .foregroundColor(.black)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 7)
                            .background(ObsidianTheme.emerald, in: Capsule())
                    }
                    .tag(2)
                }
                .tabViewStyle(.page(indexDisplayMode: .always))
                .frame(height: 270)

                Button {
                    if slideIndex < 2 {
                        withAnimation { slideIndex += 1 }
                    } else {
                        onDismiss()
                    }
                } label: {
                    Text(slideIndex < 2 ? "Próximo" : "Começar Nova Semana")
                        .font(.subheadline.bold())
                        .foregroundColor(.black)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(Color.white, in: Capsule())
                }
            }
            .padding(20)
            .background(Color(rgbHex: 0x14151A), in: RoundedRectangle(cornerRadius: 24))
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(ObsidianTheme.gold.opacity(0.5), lineWidth: 1.5))
            .padding(.horizontal, 20)
        }
    }

    @MainActor
    private func renderShareStoryImage() {
        let card = VStack(spacing: 18) {
            Text("BOLÃO DOS VÉI")
                .font(.caption.bold())
                .foregroundColor(ObsidianTheme.emerald)
            Text("🏆 CAMPEÃO DA \(lastWeek.weekLabel.uppercased())")
                .font(.headline.bold())
                .foregroundColor(ObsidianTheme.gold)
            if let champ = champion {
                Text(champ.name)
                    .font(.title2.bold())
                    .foregroundColor(.white)
                Text("\(champ.points) PTS • \(champ.exactHits) CRAVADAS")
                    .font(.subheadline.bold().monospacedDigit())
                    .foregroundColor(ObsidianTheme.emerald)
            }
        }
        .frame(width: 360, height: 640)
        .background(Color(rgbHex: 0x09090B))

        let renderer = ImageRenderer(content: card)
        renderer.scale = 2.0
        shareImage = renderer.uiImage
    }
}
