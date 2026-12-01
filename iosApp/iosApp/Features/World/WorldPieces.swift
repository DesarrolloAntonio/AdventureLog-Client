import SwiftUI
import ComposeApp

/// A two-letter code in a soft circle, as the canvas marks countries and continents.
struct CodeBadge: View {
    let code: String
    let tone: Theme.Tone
    var size: CGFloat = 30

    var body: some View {
        Text(code.uppercased())
            .font(.system(size: size * 0.36, weight: .bold))
            .foregroundStyle(tone.ink)
            .frame(width: size, height: size)
            .background(tone.fill, in: .circle)
            .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
            .accessibilityHidden(true)
    }
}

/// The continents the canvas groups by, read from a country's UN subregion.
enum Continent: CaseIterable {
    case europe, asia, africa, americas, oceania

    init?(subregion: String?) {
        guard let s = subregion?.lowercased() else { return nil }
        if s.contains("europe") { self = .europe }
        else if s.contains("asia") { self = .asia }
        else if s.contains("africa") { self = .africa }
        else if s.contains("america") || s.contains("caribbean") { self = .americas }
        else if ["australia", "zealand", "polynesia", "melanesia", "micronesia"].contains(where: s.contains) { self = .oceania }
        else { return nil }
    }

    var name: String {
        switch self {
        case .europe: "Europe"
        case .asia: "Asia"
        case .africa: "Africa"
        case .americas: "Americas"
        case .oceania: "Oceania"
        }
    }

    var code: String {
        switch self {
        case .europe: "EU"
        case .asia: "AS"
        case .africa: "AF"
        case .americas: "AM"
        case .oceania: "OC"
        }
    }

    var tone: Theme.Tone {
        switch self {
        case .europe: .mint
        case .asia: .blue
        case .africa: .amber
        case .americas: .coral
        case .oceania: .green
        }
    }
}

/// The flag emoji for an ISO country code: "NO" → 🇳🇴.
func flag(_ code: String) -> String {
    code.uppercased().unicodeScalars.compactMap { UnicodeScalar(127397 + $0.value) }.map(String.init).joined()
}

func plural(_ n: Int, _ one: String, _ many: String? = nil) -> String {
    n == 1 ? "1 \(one)" : "\(n) \(many ?? one + "s")"
}

/// A country's two letters in a round badge, as iOS marks things: the look comes from the code, so
/// a country keeps its colour wherever it shows; the first look is solid teal, the others soft.
struct CountryStamp: View {
    let code: String
    var size: CGFloat = 56
    /// On a teal card: white, with the code in teal, whatever its usual look.
    var onHero = false

    private static let looks: [(fill: Color, ink: Color)] = [
        (Theme.accent, Theme.onAccent),
        (Theme.Tone.blue.fill, Theme.Tone.blue.ink),
        (Theme.Tone.mint.fill, Theme.Tone.mint.ink),
        (Color(light: 0xC6F1F6, dark: 0x16424A), Theme.accent),
    ]

    var body: some View {
        let look = Self.looks[code.unicodeScalars.reduce(0) { $0 + Int($1.value) } % Self.looks.count]
        Text(code.uppercased())
            .font(.system(size: size * 0.34, weight: .bold, design: .rounded))
            .foregroundStyle(onHero ? Color(light: 0x0B7A84, dark: 0x0B7A84) : look.ink)
            .frame(width: size, height: size)
            .background(onHero ? Color.white : look.fill, in: .circle)
            .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
            .accessibilityHidden(true)
    }
}

/// A country's code in a small round badge at the head of its row: teal once visited.
struct CountryCode: View {
    let code: String
    let visited: Bool

    var body: some View {
        CodeBadge(code: code, tone: visited ? .teal : .blue, size: 36)
            .saturation(visited ? 1 : 0)
            .opacity(visited ? 1 : 0.75)
    }
}
