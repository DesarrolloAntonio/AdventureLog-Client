import SwiftUI

/// The pieces the list screens share, as Android lays them out: a search field with a round
/// button beside it, the pills under it that open a sheet each, and the rows those sheets choose
/// from.

/// A round frosted button the height of the search field beside it: the view switch on Places,
/// filters on Collections, the map on World.
struct RoundFieldButton: View {
    let systemImage: String
    let label: String
    var badge: Int = 0
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(Theme.ink)
                .frame(width: 44, height: 44)
                .mistCard(radius: 22)
                .overlay(alignment: .topTrailing) {
                    if badge > 0 {
                        Text("\(badge)")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(Theme.onAccent)
                            .frame(minWidth: 18, minHeight: 18)
                            .background(Theme.accent, in: .capsule)
                            .offset(x: 4, y: -4)
                    }
                }
        }
        .buttonStyle(.plain)
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .accessibilityLabel(badge > 0 ? "\(label), \(badge) on" : label)
    }
}

/// A pill that opens a sheet: "Filters", "Category ▾", "Sort: Updated". Teal while it narrows
/// or reorders the list, frosted otherwise.
struct SheetPill: View {
    let title: String
    var systemImage: String?
    var trailingImage: String?
    var active = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let systemImage { Image(systemName: systemImage).font(.footnote.weight(.semibold)) }
                Text(title).lineLimit(1)
                if let trailingImage { Image(systemName: trailingImage).font(.caption.weight(.bold)) }
            }
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(active ? Theme.onAccent : Theme.ink)
            .padding(.horizontal, 14)
            .frame(minHeight: 36)
            .background { if active { Capsule().fill(Theme.accent) } }
        }
        .buttonStyle(.plain)
        .background { if !active { Color.clear.mistCard(radius: 18) } }
        .accessibilityAddTraits(active ? .isSelected : [])
    }
}

/// A segmented choice with a count in each segment: "All 22 · Visited 10 · Planned 12", as
/// Android's connected group. The selected one is solid ink, the others frosted.
struct CountSegments<Value: Hashable>: View {
    let options: [(value: Value, title: String, count: Int?)]
    @Binding var selection: Value

    var body: some View {
        HStack(spacing: 4) {
            ForEach(options.indices, id: \.self) { i in
                let option = options[i]
                let on = option.value == selection
                Button { selection = option.value } label: {
                    // At the largest text sizes the count goes under the word, then away, before
                    // the word is cut: "Visit…" said nothing.
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 5) {
                            Text(option.title).lineLimit(1)
                            if let count = option.count {
                                Text("\(count)").monospacedDigit().opacity(on ? 0.85 : 0.6)
                            }
                        }
                        VStack(spacing: 0) {
                            Text(option.title).lineLimit(1)
                            if let count = option.count {
                                Text("\(count)").font(.caption.weight(.semibold)).monospacedDigit().opacity(on ? 0.85 : 0.6)
                            }
                        }
                        Text(option.title).lineLimit(1).minimumScaleFactor(0.5)
                    }
                    .padding(.horizontal, 4)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(on ? Theme.onAccent : Theme.ink)
                    .frame(maxWidth: .infinity, minHeight: 40)
                    .background { if on { Capsule().fill(Theme.accent) } }
                    .contentShape(.capsule)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(4)
        .mistCard(radius: 24)
    }
}

/// A choice in a sheet's list: an icon in a soft square, its name, and a tick when chosen.
struct SheetChoiceRow: View {
    let title: String
    let systemImage: String
    let selected: Bool
    var last = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: systemImage)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(selected ? Theme.onAccent : Theme.muted)
                    .frame(width: 34, height: 34)
                    .background(selected ? Theme.accent : Theme.separator, in: .rect(cornerRadius: 10, style: .continuous))
                Text(title).font(.body.weight(.semibold)).foregroundStyle(Theme.ink)
                Spacer(minLength: 8)
                if selected {
                    Image(systemName: "checkmark").font(.body.weight(.bold)).foregroundStyle(Theme.accent)
                }
            }
            .padding(.horizontal, 14)
            .frame(minHeight: 56)
            .background(selected ? Theme.Tone.teal.fill.opacity(0.7) : .clear)
            .contentShape(.rect)
            .overlay(alignment: .bottom) {
                if !last { Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, 60) }
            }
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

/// A small teal heading inside a sheet, as Android's ("Direction", "Trip status").
struct SheetHeading: View {
    let text: String
    var body: some View {
        Text(text).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.accent)
            .padding(.horizontal, 4)
            .accessibilityAddTraits(.isHeader)
    }
}

/// A postage stamp's edge: a circle whose rim waves in and out, as Android marks countries
/// ("Your stamps", a country's page).
struct StampShape: Shape {
    var lobes = 9
    var depth: CGFloat = 0.07

    func path(in rect: CGRect) -> Path {
        let c = CGPoint(x: rect.midX, y: rect.midY)
        let r = min(rect.width, rect.height) / 2
        var path = Path()
        let steps = 180
        for i in 0...steps {
            let a = Double(i) / Double(steps) * 2 * .pi
            let radius = r * (1 - depth + depth * CGFloat(cos(Double(lobes) * a)))
            let p = CGPoint(x: c.x + radius * CGFloat(cos(a)), y: c.y + radius * CGFloat(sin(a)))
            if i == 0 { path.move(to: p) } else { path.addLine(to: p) }
        }
        path.closeSubpath()
        return path
    }
}
