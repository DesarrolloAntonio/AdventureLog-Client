import SwiftUI

/// The pieces the list screens share. The screens are laid out as Android's (a search field with a
/// round button beside it, a choice of what to show, the pills that narrow or order the list), but
/// every piece is drawn the iOS way: frosted glass, the system's segmented control, menus with
/// ticks and grouped lists.

/// The round frosted face of the button beside a search field.
struct RoundFieldLabel: View {
    let systemImage: String
    var badge: Int = 0

    var body: some View {
        Image(systemName: systemImage)
            .font(.system(size: 16, weight: .medium))
            .foregroundStyle(Theme.ink)
            .frame(width: 40, height: 40)
            .mistCard(radius: 20)
            .overlay(alignment: .topTrailing) {
                if badge > 0 {
                    Text("\(badge)")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(Theme.onAccent)
                        .frame(minWidth: 17, minHeight: 17)
                        .background(Theme.accent, in: .circle)
                        .offset(x: 3, y: -3)
                }
            }
            .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }
}

/// A round frosted button the height of the search field beside it: the view switch on Places,
/// the map on World.
struct RoundFieldButton: View {
    let systemImage: String
    let label: String
    var badge: Int = 0
    let action: () -> Void

    var body: some View {
        Button(action: action) { RoundFieldLabel(systemImage: systemImage, badge: badge) }
            .buttonStyle(.plain)
            .accessibilityLabel(badge > 0 ? "\(label), \(badge) on" : label)
    }
}

/// What a pill shows: "Filters", "Category ⌄", "↓ Updated". Used as a button's label or a menu's.
struct PillLabel: View {
    let title: String
    var systemImage: String?
    var trailingImage: String?
    var active = false

    var body: some View {
        HStack(spacing: 5) {
            if let systemImage { Image(systemName: systemImage).font(.caption.weight(.semibold)) }
            Text(title).lineLimit(1)
            if let trailingImage { Image(systemName: trailingImage).font(.caption2.weight(.bold)) }
        }
        .font(.subheadline.weight(.medium))
        .foregroundStyle(active ? Theme.onAccent : Theme.ink)
        .padding(.horizontal, 12)
        .frame(minHeight: 32)
        .contentShape(.capsule)
    }
}

extension View {
    /// A pill's ground: teal while it narrows or reorders the list, frosted otherwise. Set on the
    /// button or menu itself, not inside its label, where a menu would drop it.
    func pillBackground(_ active: Bool) -> some View {
        background {
            if active { Capsule().fill(Theme.accent) } else { Color.clear.mistCard(radius: 16) }
        }
    }
}

/// A pill that opens a sheet or acts at once.
struct SheetPill: View {
    let title: String
    var systemImage: String?
    var trailingImage: String?
    var active = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            PillLabel(title: title, systemImage: systemImage, trailingImage: trailingImage, active: active)
        }
        .buttonStyle(.plain)
        .pillBackground(active)
        .accessibilityAddTraits(active ? .isSelected : [])
    }
}

/// A choice of what the list shows, as the system's segmented control, each with its count when
/// there is one: "All 22 · Visited 10 · Planned 12".
struct CountSegments<Value: Hashable>: View {
    let options: [(value: Value, title: String, count: Int?)]
    @Binding var selection: Value

    var body: some View {
        Picker("Show", selection: $selection) {
            ForEach(options.indices, id: \.self) { i in
                let option = options[i]
                Text(option.count.map { "\(option.title) \($0)" } ?? option.title).tag(option.value)
            }
        }
        .pickerStyle(.segmented)
        .labelsHidden()
    }
}

/// A list item as a frosted card of its own, the same on Places, a trip's places and Collections:
/// a square photo inside the card's edge, then the title, a line under it and an optional tag.
///
/// The photo keeps its square at every text size: drawn the full height of the row, it became a
/// tall sliver once a large text size wrapped the title. And there is no "…" column: each screen
/// hangs the item's actions on a long press (`contextMenu`), so the text has the card's whole width.
struct ThumbCard<Thumb: View, Tag: View>: View {
    let title: String
    let detail: String
    @ViewBuilder var thumb: () -> Thumb
    @ViewBuilder var tag: () -> Tag
    @Environment(\.dynamicTypeSize) private var typeSize
    @ScaledMetric(relativeTo: .body) private var side: CGFloat = 72

    var body: some View {
        let large = typeSize.isAccessibilitySize
        let inset: CGFloat = 8
        let photo = large ? 64 : min(side, 88)
        HStack(spacing: 12) {
            thumb()
                .frame(width: photo, height: photo)
                // Concentric with the card: its radius less the gap between them.
                .clipShape(.rect(cornerRadius: Theme.Radius.card - inset, style: .continuous))
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.body.weight(.semibold)).foregroundStyle(Theme.ink).lineLimit(large ? 4 : 2)
                if !detail.isEmpty {
                    Text(detail).font(.subheadline).foregroundStyle(Theme.muted).lineLimit(large ? 3 : 2)
                }
                tag().padding(.top, 3)
            }
            .padding(.vertical, 4)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(inset)
        .mistCard()
        .contentShape(.rect(cornerRadius: Theme.Radius.card, style: .continuous))
        // The long press lifts the card itself, its own corners, not a grey box around it.
        .contentShape(.contextMenuPreview, .rect(cornerRadius: Theme.Radius.card, style: .continuous))
    }
}

/// Lays its children out in rows, wrapping to the next when one is full.
struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, row: CGFloat = 0, widest: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x > 0, x + size.width > width { x = 0; y += row + spacing; row = 0 }
            x += size.width + spacing
            widest = max(widest, x - spacing)
            row = max(row, size.height)
        }
        return CGSize(width: min(widest, width), height: y + row)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, row: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x > bounds.minX, x + size.width > bounds.maxX { x = bounds.minX; y += row + spacing; row = 0 }
            view.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            row = max(row, size.height)
        }
    }
}
