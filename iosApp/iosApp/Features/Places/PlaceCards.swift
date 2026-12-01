import SwiftUI
import ComposeApp

/// A place in a list, laid out as Android's row (the photo the full height of the row on its left,
/// the name, "Kyoto · General · ★ 5", the "…" menu) and drawn as an iOS grouped row: rows share
/// one card with hairlines between them, and the place's state is a small tag under its name.
///
/// The row is a plain label with a tap: each screen decides where the place opens, which keeps
/// it out of the value-link trap a pushed screen falls into.
struct PlaceListRow<Actions: View>: View {
    let place: Location
    /// The last row of its card draws no hairline under it.
    var last = false
    let open: () -> Void
    @ViewBuilder var actions: () -> Actions
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let large = typeSize.isAccessibilitySize
        let photoWidth: CGFloat = large ? 60 : 76
        HStack(spacing: 0) {
            Button(action: open) {
                HStack(spacing: 12) {
                    PlacePhoto(place: place, glyph: .title3)
                        .frame(width: photoWidth)
                        .frame(maxHeight: .infinity)
                        .clipped()
                    VStack(alignment: .leading, spacing: 3) {
                        Text(place.name).font(.body.weight(.semibold)).foregroundStyle(Theme.ink).lineLimit(large ? 4 : 2)
                        let line = rowLine(place)
                        if !line.isEmpty {
                            Text(line).font(.subheadline).foregroundStyle(Theme.muted).lineLimit(large ? 3 : 2)
                        }
                        visitTag(place).padding(.top, 3)
                    }
                    .padding(.vertical, 12)
                    Spacer(minLength: 4)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)

            if Actions.self != EmptyView.self {
                Menu { actions() } label: {
                    Image(systemName: "ellipsis")
                        .font(.body.weight(.semibold))
                        .foregroundStyle(Theme.glyph)
                        .frame(width: 40, height: 44)
                        .contentShape(.rect)
                }
                .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
                .accessibilityLabel("More for \(place.name)")
            } else {
                Image(systemName: "chevron.right")
                    .font(.footnote.weight(.bold))
                    .foregroundStyle(Theme.glyph)
                    .padding(.trailing, 14)
                    .accessibilityHidden(true)
            }
        }
        .frame(minHeight: 76)
        .fixedSize(horizontal: false, vertical: true)
        .overlay(alignment: .bottom) {
            if !last { Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, photoWidth + 12) }
        }
        .accessibilityElement(children: .contain)
    }

    /// "Kyoto · General · ★ 5".
    private func rowLine(_ place: Location) -> String {
        let stars = place.rating?.doubleValue ?? 0
        let rating = stars > 0 ? "★ \(stars.formatted(.number.precision(.fractionLength(0...1))))" : ""
        return [placeLine(place), rating].filter { !$0.isEmpty }.joined(separator: " · ")
    }
}

extension PlaceListRow where Actions == EmptyView {
    init(place: Location, last: Bool = false, open: @escaping () -> Void) {
        self.init(place: place, last: last, open: open) { EmptyView() }
    }
}

/// A place as Android's photo view: the photo across the whole width at 3:2, with the name, where
/// it is, its stars and its category over a dark fade at the bottom, and the "…" menu on top.
struct PlacePhotoCard<Actions: View>: View {
    let place: Location
    let open: () -> Void
    @ViewBuilder var actions: () -> Actions

    var body: some View {
        Button(action: open) {
            Color.clear
                .aspectRatio(3 / 2, contentMode: .fit)
                .overlay { PlacePhoto(place: place, glyph: .system(size: 54)) }
                .overlay {
                    LinearGradient(colors: [.black.opacity(0), .black.opacity(0.7)], startPoint: .center, endPoint: .bottom)
                }
                .overlay(alignment: .bottomLeading) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(place.name).font(.title3.weight(.bold)).lineLimit(2)
                        let whereText = whereabouts(place)
                        if !whereText.isEmpty {
                            Label(whereText, systemImage: "mappin.and.ellipse").font(.footnote.weight(.medium)).lineLimit(1)
                        }
                        HStack(spacing: 8) {
                            let stars = Int(place.rating?.doubleValue ?? 0)
                            if stars > 0 { Text(String(repeating: "★", count: min(stars, 5))) }
                            if let category = place.category { Text(category.displayName) }
                            if place.isVisited { Label("Visited", systemImage: "checkmark").labelStyle(.titleAndIcon) }
                        }
                        .font(.footnote.weight(.semibold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        // One line over the photo: past this the words broke mid-word ("GENER-AL").
                        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
                    }
                    .foregroundStyle(.white)
                    .shadow(color: .black.opacity(0.35), radius: 3, y: 1)
                    .padding(16)
                }
                .clipShape(.rect(cornerRadius: 22, style: .continuous))
                .contentShape(.rect(cornerRadius: 22))
        }
        .buttonStyle(.plain)
        .overlay(alignment: .topTrailing) {
            if Actions.self != EmptyView.self {
                // A dark disc behind the dots so they read on a bright sky; on a dark photo it
                // all but disappears, which is fine: the dots read there anyway.
                Menu { actions() } label: {
                    Image(systemName: "ellipsis")
                        .font(.body.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .contentShape(.circle)
                }
                .background(Circle().fill(.black.opacity(0.4)))
                .padding(10)
                .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
                .accessibilityLabel("More for \(place.name)")
            }
        }
        .shadow(color: Color(light: 0x14465A, dark: 0x000000).opacity(0.18), radius: 12, y: 7)
        .accessibilityElement(children: .contain)
    }
}

/// A place's cover, or its category's emoji on soft teal when it has none.
struct PlacePhoto: View {
    let place: Location
    var glyph: Font = .title2

    var body: some View {
        RemoteImage(url: primaryPhoto(place)) {
            Rectangle().fill(Theme.Tone.teal.fill)
                .overlay(Text(place.category?.icon ?? "📍").font(glyph))
        }
    }
}

/// The green tick a visited place wears on its photo.
struct VisitedTick: View {
    var body: some View {
        Image(systemName: "checkmark")
            .font(.system(size: 11, weight: .heavy))
            .foregroundStyle(.white)
            .frame(width: 22, height: 22)
            .background(Theme.Tone.green.ink, in: .circle)
            .overlay(Circle().strokeBorder(.white, lineWidth: 1.5))
            .accessibilityLabel("Visited")
    }
}

/// "Kyoto · General", as Android's `placeRowDetail`: the region, or the first part of what the
/// place was saved with, then its category.
func placeLine(_ place: Location) -> String {
    let region = place.region?.name.trimmingCharacters(in: .whitespaces) ?? ""
    let saved = place.location?.split(separator: ",").first.map { $0.trimmingCharacters(in: .whitespaces) } ?? ""
    return [region.isEmpty ? saved : region, place.category?.displayName ?? ""].filter { !$0.isEmpty }.joined(separator: " · ")
}

/// A visit booked after today, if there is one.
func nextVisit(_ place: Location) -> Date? {
    let today = Calendar.current.startOfDay(for: .now)
    return place.visits.compactMap { $0.startDate.flatMap(DayRange.day) }.filter { $0 > today }.min()
}
