import SwiftUI
import UIKit

/// Tema escolhido em Configurações > Temas dos Clubes. O ContentView muda de `.id` quando ele troca,
/// então todas as telas releem as cores do ObsidianTheme.
enum ActiveTheme {
    static var preset: AppThemePreset = ClubThemesCatalog.defaultTheme
}

/// Contraste da WCAG 2.x sobre cores ARGB, as mesmas contas do Android (ClubContrast.kt, com teste nos 68 temas).
enum ClubContrast {
    static func luminance(_ argb: UInt64) -> Double {
        func channel(_ shift: UInt64) -> Double {
            let c = Double((argb >> shift) & 0xFF) / 255
            return c <= 0.03928 ? c / 12.92 : pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    static func ratio(_ a: UInt64, _ b: UInt64) -> Double {
        let la = luminance(a), lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /// Preto ou branco sobre `bg`, o de maior contraste (preto puro: no pior fundo o par garante 4,58:1).
    static func readableOn(_ bg: UInt64) -> UInt64 {
        ratio(0xFF000000, bg) >= ratio(0xFFFFFFFF, bg) ? 0xFF000000 : 0xFFFFFFFF
    }

    /// `fg` puxada para o branco (fundo escuro) ou o preto (fundo claro) até passar de `minimum` sobre todos os fundos.
    static func legible(_ fg: UInt64, on backgrounds: [UInt64], minimum: Double = 4.5) -> UInt64 {
        if backgrounds.allSatisfy({ ratio(fg, $0) >= minimum }) { return fg }
        let target: UInt64 = (backgrounds.map(luminance).max() ?? 0) < 0.18 ? 0xFFFFFFFF : 0xFF000000
        for step in 1...20 {
            let mixed = mix(fg, target, Double(step) / 20)
            if backgrounds.allSatisfy({ ratio(mixed, $0) >= minimum }) { return mixed }
        }
        return target
    }

    private static func mix(_ a: UInt64, _ b: UInt64, _ t: Double) -> UInt64 {
        func channel(_ shift: UInt64) -> UInt64 {
            let ca = Double((a >> shift) & 0xFF), cb = Double((b >> shift) & 0xFF)
            return UInt64(max(0, min(255, (ca + (cb - ca) * t).rounded()))) << shift
        }
        return 0xFF000000 | channel(16) | channel(8) | channel(0)
    }
}

extension AppThemePreset {
    /// Cor de destaque do clube, crua (amostra de cor). Para texto use brandText; para fundo, brandFill.
    var accentColor: Color { Color(argbHex: accent) }

    /// Preenchimento de destaque (seleção, aba ativa, botão principal): a cor do clube quando se distingue do card
    /// (3:1); senão, o preto/branco de sempre. Igual ao Android.
    var brandFill: Color { Color(argbHex: brandFillHex) }
    /// Texto sobre o destaque: preto ou branco, o de maior contraste.
    var onBrandFill: Color { Color(argbHex: ClubContrast.readableOn(brandFillHex)) }
    /// A cor do clube para texto e ícone: ajustada até 4,5:1 sobre o card e a superfície.
    var brandText: Color { Color(argbHex: ClubContrast.legible(accent, on: [card, surface])) }

    private var brandFillHex: UInt64 { ClubContrast.ratio(accent, card) >= 3 ? accent : textPrimary }

    /// Sigla do ticker: uma palavra = 3 primeiras letras ("FLA"); mais de uma = inicial + 2 letras da última
    /// ("Real Madrid" = "RMA"). O padrão mantém o "OBS" da v1.2.
    var badgeTag: String {
        if id == ClubThemesCatalog.defaultTheme.id { return "OBS" }
        let words = name.folding(options: .diacriticInsensitive, locale: Locale(identifier: "pt_BR"))
            .uppercased()
            .split(whereSeparator: { !$0.isLetter })
            .filter { !["DE", "DO", "DA", "DOS", "DAS"].contains(String($0)) }
        guard let first = words.first else { return "" }
        guard words.count > 1, let lastWord = words.last else { return String(first.prefix(3)) }
        return String(first.prefix(1)) + String(lastWord.prefix(2))
    }
}

/// Fundo de cada tema de clube, portado de ClubThemeBackdrop.kt: degradê do clube, padrão da camisa/estádio,
/// mascote e, na tela cheia, o escudo como marca d'água.
struct ClubThemeBackdrop: View {
    let theme: AppThemePreset
    /// true = tela cheia (mascote grande e escudo de marca d'água); false = card do seletor de temas.
    var showLargeMascot: Bool = true
    /// false = sem mascote (a faixa do topo leva só degradê + padrão).
    var showMascot: Bool = true

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Color(argbHex: theme.gradientTop), Color(argbHex: theme.gradientMid), Color(argbHex: theme.gradientBottom)],
                startPoint: .top,
                endPoint: .bottom
            )

            Canvas { context, size in
                ClubPatternPainter.draw(theme: theme, in: &context, size: size)
            }

            if showMascot, let asset = theme.mascotAsset, let image = UIImage(named: asset) {
                if showLargeMascot {
                    // No Android o padding fica dentro do size(216): a imagem ocupa 208 x 132.
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFit()
                        .frame(width: 208, height: 132)
                        .opacity(theme.isLightTheme ? 0.19 : 0.22)
                        .padding(.leading, 8)
                        .padding(.bottom, 84)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
                } else {
                    ZStack {
                        Circle().fill(
                            RadialGradient(
                                colors: [Color(argbHex: theme.accent).opacity(theme.isLightTheme ? 0.20 : 0.28), .clear],
                                center: .center,
                                startRadius: 0,
                                endRadius: 46
                            )
                        )
                        Image(uiImage: image)
                            .resizable()
                            .scaledToFit()
                            .frame(width: 80, height: 80)
                            .opacity(0.96)
                    }
                    .frame(width: 92, height: 92)
                    .offset(x: 4, y: 4)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                }
            }

            if showLargeMascot, let url = URL(string: theme.logoUrl), !theme.logoUrl.isEmpty {
                AsyncImage(url: url) { image in
                    image.resizable().scaledToFit()
                } placeholder: {
                    Color.clear
                }
                .frame(width: 180, height: 180)
                .opacity(theme.isLightTheme ? 0.10 : 0.08)
                .padding(.trailing, 10)
                .padding(.bottom, 92)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
            }
        }
        .accessibilityHidden(true)
    }
}

/// Faixa do clube no topo (o "cachecol"), como no Android: degradê + padrão só atrás do cabeçalho, sumindo
/// para baixo. Atrás do conteúdo não há padrão: as faixas fixas sob a lista rolando pareciam defeito, e o
/// mascote e o escudo ficavam cobertos pelos cards.
struct ClubBand: View {
    let theme: AppThemePreset
    /// Quanto a lista embaixo rolou (pt). O padrão sobe a 0,5x e some em 120 pt; com Reduzir Movimento só some.
    var scrolled: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ClubThemeBackdrop(theme: theme, showLargeMascot: false, showMascot: false)
            .mask(
                LinearGradient(
                    stops: [.init(color: .black, location: 0.4), .init(color: .clear, location: 0.85)],
                    startPoint: .top,
                    endPoint: .bottom
                )
            )
            .offset(y: reduceMotion ? 0 : -0.5 * min(scrolled, 120))
            .opacity(1 - min(scrolled, 120) / 120)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

/// A faixa ligada à rolagem: só ela redesenha quando a lista rola.
struct ScrollingClubBand: View {
    let theme: AppThemePreset
    @ObservedObject var scroll: BandScroll

    var body: some View {
        ClubBand(theme: theme, scrolled: scroll.offset)
    }
}

/// Quanto a lista sob a faixa rolou, como no Android (ClubBandScroll). O iOS 16 não lê a rolagem: cada ScrollView
/// leva um BandScrollReader no fundo do conteúdo e o .coordinateSpace(name: BandScroll.space).
final class BandScroll: ObservableObject {
    static let space = "bandScroll"
    @Published var offset: CGFloat = 0
}

private struct BandScrollKey: EnvironmentKey {
    static let defaultValue: BandScroll? = nil
}

extension EnvironmentValues {
    var bandScroll: BandScroll? {
        get { self[BandScrollKey.self] }
        set { self[BandScrollKey.self] = newValue }
    }
}

/// Fundo do conteúdo do ScrollView: avisa a faixa de quanto a lista rolou. Para de publicar depois de 120 pt, onde
/// a faixa já sumiu. Sem BandScroll no ambiente não faz nada.
struct BandScrollReader: View {
    @Environment(\.bandScroll) private var bandScroll

    var body: some View {
        GeometryReader { g in
            Color.clear.onChange(of: g.frame(in: .named(BandScroll.space)).minY) { y in
                let value = min(max(0, -y), 120)
                if let bandScroll, bandScroll.offset != value { bandScroll.offset = value }
            }
        }
    }
}

/// Os 10 padrões de fundo do Android. Os números de lá são pixels numa tela de densidade 2,625 (420 dpi);
/// aqui viram pontos com `px`, para o desenho ficar com a mesma escala na tela.
private enum ClubPatternPainter {
    private static let px: CGFloat = 1 / 2.625

    static func draw(theme: AppThemePreset, in context: inout GraphicsContext, size: CGSize) {
        let w = size.width
        let h = size.height
        let primary = Color(argbHex: theme.accent).opacity(theme.isLightTheme ? 0.11 : 0.10)
        let secondary = Color(argbHex: theme.secondary).opacity(theme.isLightTheme ? 0.08 : 0.07)

        switch theme.pattern {
        case .cleanDark:
            let step = 28 * px
            let center = CGPoint(x: w * 0.5, y: h * 0.16)
            let maxRadius = w * 0.85
            var y = step * 0.5
            while y < h * 0.72 {
                var x = step * 0.5
                while x < w {
                    let dist = hypot(x - center.x, y - center.y)
                    let falloff = min(max(1 - dist / maxRadius, 0), 1)
                    if falloff > 0.02 {
                        let r = 1.6 * px
                        context.fill(
                            Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)),
                            with: .color(.white.opacity(0.085 * falloff * falloff))
                        )
                    }
                    x += step
                }
                y += step
            }

        case .horizontalHoops:
            let bandH = h / 10
            for i in stride(from: 0, to: 10, by: 2) {
                context.fill(Path(CGRect(x: 0, y: CGFloat(i) * bandH, width: w, height: bandH * 0.72)), with: .color(primary))
            }

        case .verticalStripes:
            let stripeW = w / 9
            for i in stride(from: 0, to: 9, by: 2) {
                context.fill(Path(CGRect(x: CGFloat(i) * stripeW, y: 0, width: stripeW * 0.68, height: h)), with: .color(primary))
            }

        case .diagonalSash:
            var sash = Path()
            sash.move(to: CGPoint(x: -w * 0.1, y: h * 0.18))
            sash.addLine(to: CGPoint(x: w * 0.25, y: h * 0.12))
            sash.addLine(to: CGPoint(x: w * 1.15, y: h * 0.78))
            sash.addLine(to: CGPoint(x: w * 0.80, y: h * 0.85))
            sash.closeSubpath()
            context.fill(sash, with: .color(primary))
            var thin = Path()
            thin.move(to: CGPoint(x: -w * 0.1, y: h * 0.29))
            thin.addLine(to: CGPoint(x: w * 0.80, y: h * 0.91))
            context.stroke(thin, with: .color(secondary), lineWidth: 7 * px)

        case .tricolorBands:
            context.fill(Path(CGRect(x: 0, y: h * 0.26, width: w, height: h * 0.07)), with: .color(primary))
            context.fill(Path(CGRect(x: 0, y: h * 0.34, width: w, height: h * 0.035)), with: .color(secondary))
            context.fill(Path(CGRect(x: 0, y: h * 0.67, width: w, height: h * 0.06)), with: .color(primary))

        case .royalCrownRays:
            let center = CGPoint(x: w * 0.5, y: h * 0.20)
            for i in 0..<12 {
                let angle = Double(i) * 30 * .pi / 180
                var ray = Path()
                ray.move(to: center)
                ray.addLine(to: CGPoint(x: center.x + CGFloat(cos(angle)) * h * 0.9, y: center.y + CGFloat(sin(angle)) * h * 0.9))
                context.stroke(ray, with: .color(i % 2 == 0 ? primary : secondary), lineWidth: 18 * px)
            }

        case .starConstellation:
            let positions = [
                CGPoint(x: w * 0.18, y: h * 0.24), CGPoint(x: w * 0.78, y: h * 0.28), CGPoint(x: w * 0.50, y: h * 0.48),
                CGPoint(x: w * 0.26, y: h * 0.72), CGPoint(x: w * 0.82, y: h * 0.76)
            ]
            for (idx, pos) in positions.enumerated() {
                let r = (idx == 2 ? 34 : 22) * px
                context.fill(fivePointStar(center: pos, outer: r, inner: r * 0.42), with: .color(idx % 2 == 0 ? primary : secondary))
            }

        case .palmWaves:
            for i in 0..<5 {
                let baseY = h * (0.20 + CGFloat(i) * 0.16)
                var wave = Path()
                wave.move(to: CGPoint(x: 0, y: baseY))
                wave.addCurve(
                    to: CGPoint(x: w, y: baseY),
                    control1: CGPoint(x: w * 0.33, y: baseY - 60 * px),
                    control2: CGPoint(x: w * 0.66, y: baseY + 60 * px)
                )
                context.stroke(wave, with: .color(i % 2 == 0 ? primary : secondary), lineWidth: 12 * px)
            }

        case .diamondChecker:
            let step = 126 * px
            let half = 34 * px
            var diamonds = Path()
            var y: CGFloat = 0
            while y < h + step {
                var x: CGFloat = 0
                while x < w + step {
                    diamonds.move(to: CGPoint(x: x, y: y - half))
                    diamonds.addLine(to: CGPoint(x: x + half, y: y))
                    diamonds.addLine(to: CGPoint(x: x, y: y + half))
                    diamonds.addLine(to: CGPoint(x: x - half, y: y))
                    diamonds.closeSubpath()
                    x += step
                }
                y += step
            }
            context.stroke(diamonds, with: .color(primary), lineWidth: 3.5 * px)

        case .stadiumLights:
            // Dois refletores: no alto à esquerda e embaixo à direita.
            func glow(_ center: CGPoint, _ radius: CGFloat, _ color: Color) {
                let r = max(radius, 1)
                context.fill(
                    Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)),
                    with: .radialGradient(Gradient(colors: [color, .clear]), center: center, startRadius: 0, endRadius: r)
                )
            }
            glow(CGPoint(x: w * 0.15, y: h * 0.12), w * 0.80, primary)
            glow(CGPoint(x: w * 0.88, y: h * 0.85), w * 0.72, secondary)
        }
    }

    private static func fivePointStar(center: CGPoint, outer: CGFloat, inner: CGFloat) -> Path {
        var path = Path()
        for i in 0..<10 {
            let r = i % 2 == 0 ? outer : inner
            let angle = (-90 + Double(i) * 36) * .pi / 180
            let point = CGPoint(x: center.x + CGFloat(cos(angle)) * r, y: center.y + CGFloat(sin(angle)) * r)
            if i == 0 { path.move(to: point) } else { path.addLine(to: point) }
        }
        path.closeSubpath()
        return path
    }
}
