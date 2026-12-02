"""Gera ios/BolaoDosVei/Sources/ClubThemes.swift a partir de app/.../ui/theme/ClubThemes.kt.

O Kotlin é a fonte: os 68 temas de clube e o padrão (cores, liga, escudo da ESPN, mascote e padrão de fundo) saem dele sem
cópia à mão. Rodar de novo quando o Android ganhar tema novo.
"""
import re
import sys

KT = "app/src/main/java/com/bolaodosvei/app/ui/theme/ClubThemes.kt"
OUT = "ios/BolaoDosVei/Sources/ClubThemes.swift"
src = open(KT, encoding="utf-8").read()

LEAGUE = {
    "BRASILEIRAO": ".brasileirao", "PREMIER_LEAGUE": ".premierLeague", "LA_LIGA": ".laLiga",
    "CHAMPIONS_LEAGUE": ".championsLeague", "LIBERTADORES": ".libertadores",
    "COPA_DO_BRASIL": ".copaDoBrasil", "SUL_AMERICANA": ".sulAmericana",
}


def camel(upper):
    parts = upper.lower().split("_")
    return parts[0] + "".join(p.title() for p in parts[1:])


mascots = dict(re.findall(r"^\s+([A-Z_]+)\(R\.drawable\.(mascot_[a-z_]+)\)", src, re.M))
patterns = re.search(r"enum class ClubBackgroundPattern \{(.*?)\}", src, re.S).group(1)
patterns = [p.strip() for p in patterns.split(",") if p.strip()]


def swift_hex(v):
    return "0x" + v[2:].upper().rstrip("L")


themes = []
for kind, body in re.findall(r"\b(darkClub|lightClub)\((.*?)\n\s*\)", src, re.S):
    strings = re.findall(r'"((?:[^"\\]|\\.)*)"', body)
    if len(strings) < 3:  # a própria definição de darkClub/lightClub, sem tema
        continue
    tid, name, mascot_name = strings[0], strings[1], strings[2]
    mascot = re.search(r"ClubMascotType\.([A-Z_]+)", body).group(1)
    pattern = re.search(r"ClubBackgroundPattern\.([A-Z_]+)", body).group(1)
    league = re.search(r"League\.([A-Z_]+)", body).group(1)
    espn = re.search(r"League\.[A-Z_]+,\s*(\d+)", body).group(1)
    hexes = [swift_hex(h) for h in re.findall(r"(0x[0-9A-Fa-f]{8}L)", body)]
    light = kind == "lightClub"
    top, mid, bottom, accent = hexes[:4]
    secondary = hexes[4] if len(hexes) > 4 else "0xFFFFD600"
    card = hexes[5] if len(hexes) > 5 else ("0xFFFFFFFF" if light else "0xFF161923")
    border = hexes[6] if len(hexes) > 6 else ("0xFFD9CBA0" if light else "0xFF2C3142")
    themes.append(dict(
        id=tid, name=name, mascotName=mascot_name, mascot=None if mascot == "NONE" else mascots.get(mascot) or sys.exit(
            f"mascote {mascot} do tema {tid} sem PNG em ClubMascotType: copie o drawable para Sources/Mascots"),
        pattern=camel(pattern),
        league=LEAGUE[league], logo=f"https://a.espncdn.com/i/teamlogos/soccer/500/{espn}.png", light=light,
        top=top, mid=mid, bottom=bottom, accent=accent, secondary=secondary,
        surface=mid if light else top, card=card, border=border,
        textPrimary="0xFF121520" if light else "0xFFF5F7FA",
        textSecondary="0xFF525A6E" if light else "0xFFA3ACC0",
    ))

if len(themes) < 60:
    sys.exit(f"só {len(themes)} temas lidos: o formato do Kotlin mudou")


def preset(t):
    mascot = f'"{t["mascot"]}"' if t["mascot"] else "nil"  # NONE: tema sem desenho de mascote
    return (
        f'        AppThemePreset(id: "{t["id"]}", name: "{t["name"]}", mascotName: "{t["mascotName"]}", '
        f'mascotAsset: {mascot}, pattern: .{t["pattern"]}, league: {t["league"]},\n'
        f'                       logoUrl: "{t["logo"]}", isLightTheme: {str(t["light"]).lower()},\n'
        f'                       gradientTop: {t["top"]}, gradientMid: {t["mid"]}, gradientBottom: {t["bottom"]}, '
        f'accent: {t["accent"]}, secondary: {t["secondary"]},\n'
        f'                       surface: {t["surface"]}, card: {t["card"]}, border: {t["border"]}, '
        f'textPrimary: {t["textPrimary"]}, textSecondary: {t["textSecondary"]})'
    )


out = f"""// GERADO por ios/scripts/gerar_temas_swift.py a partir de app/src/main/java/com/bolaodosvei/app/ui/theme/ClubThemes.kt.
// O Android é a fonte dos temas: tema novo entra lá e este arquivo é gerado de novo.
import SwiftUI

enum ClubBackgroundPattern {{
    case {", ".join(camel(p) for p in patterns)}
}}

struct AppThemePreset: Identifiable, Equatable {{
    let id: String
    let name: String
    let mascotName: String
    /// Nome do PNG do mascote no bundle (Sources/Mascots); nil = sem mascote.
    let mascotAsset: String?
    let pattern: ClubBackgroundPattern
    let league: League?
    let logoUrl: String
    let isLightTheme: Bool
    let gradientTop: UInt64
    let gradientMid: UInt64
    let gradientBottom: UInt64
    let accent: UInt64
    let secondary: UInt64
    let surface: UInt64
    let card: UInt64
    let border: UInt64
    let textPrimary: UInt64
    let textSecondary: UInt64
}}

enum ClubThemesCatalog {{
    /// "Preto Gradiente", o visual de sempre do app.
    static let defaultTheme = AppThemePreset(
        id: "default_black", name: "Preto Gradiente", mascotName: "Padrão Bolão dos Véi",
        mascotAsset: nil, pattern: .cleanDark, league: nil, logoUrl: "", isLightTheme: false,
        gradientTop: 0xFF050507, gradientMid: 0xFF0D0F16, gradientBottom: 0xFF151822,
        accent: 0xFF00E676, secondary: 0xFFFFD600,
        surface: 0xFF10121A, card: 0xFF171A24, border: 0xFF282D3D,
        textPrimary: 0xFFF5F7FA, textSecondary: 0xFF98A0B3
    )

    static let allThemes: [AppThemePreset] = [
        defaultTheme,
{",{0}".format(chr(10)).join(preset(t) for t in themes)}
    ]

    static func findById(_ id: String?) -> AppThemePreset {{
        allThemes.first {{ $0.id == id }} ?? defaultTheme
    }}
}}
"""
open(OUT, "w", encoding="utf-8", newline="\n").write(out)
print(f"{len(themes)} temas + padrão; {sum(1 for t in themes if t['light'])} claros; "
      f"{len({t['mascot'] for t in themes if t['mascot']})} mascotes; padrões: {', '.join(camel(p) for p in patterns)}")
