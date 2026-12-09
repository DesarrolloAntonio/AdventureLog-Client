import SwiftUI
import ComposeApp

/// One country, as Android's page: its stamp and capital, how many of its regions are visited as
/// the card with a bar, a search field, then every region in one list, the visited ones in bold,
/// each with how many cities it has and the switch that marks it.
struct CountryView: View {
    let country: Country

    @StateObject private var host = ViewModelHost()
    @State private var state = CountryDetailUiState(isLoading: true, error: nil, country: nil, regions: [], searchQuery: "", message: nil)
    @State private var query = ""

    private var vm: CountryDetailViewModel { host.owner.countryDetailViewModel() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                if state.regions.isEmpty, state.isLoading {
                    ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 120)
                } else if state.regions.isEmpty, let error = state.error {
                    ContentUnavailableView {
                        Label("Couldn't load regions", systemImage: "wifi.exclamationmark")
                    } description: {
                        Text(error)
                    } actions: {
                        Button("Try again") { vm.retry() }.buttonStyle(.glassProminent)
                    }
                    .padding(.top, 60)
                } else {
                    progress
                    SearchField(text: $query, prompt: "Search regions").padding(.top, 16)
                    regions.padding(.top, 12)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 120)
        }
        // Dragging the list puts the keyboard away. The search field scrolls off with the list,
        // so without this a search typed without Return left the keyboard up for good.
        .scrollDismissesKeyboard(.immediately)
        .mistBackground()
        .navigationBarTitleDisplayMode(.large)
        .navigationTitle(country.name)
        .navigationSubtitle(subtitle)
        .opensLargeTitle()
        .onChange(of: query) { _, v in vm.onSearchQueryChanged(query: v) }
        .alert(state.message ?? "", isPresented: Binding(get: { state.message != nil }, set: { if !$0 { vm.clearMessage() } })) {
            Button("OK", role: .cancel) {}
        }
        .task { vm.load(countryCode: country.countryCode) }
        .task { for await s in vm.uiState { state = s } }
    }

    /// "Reykjavik · Northern Europe": the capital, as Android puts it under the name, then where it is.
    private var subtitle: String {
        [country.capital, country.subregion].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ")
    }

    /// The stamp, "4 / 72 regions visited" and a bar of how far through it is.
    private var progress: some View {
        let total = state.regions.isEmpty ? Int(country.numRegions) : state.regions.count
        let done = state.regions.isEmpty ? Int(country.numVisits) : Int(state.visitedCount)
        return VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 14) {
                CountryStamp(code: country.countryCode, size: 52, onHero: true)
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text("\(done)")
                        .font(.system(size: 40, weight: .bold, design: .rounded))
                        .foregroundStyle(Color(light: 0xB4F0F4, dark: 0x9BE3EA))
                        .monospacedDigit()
                    Text("/ \(total)").font(.title3.weight(.bold)).monospacedDigit()
                    Text("regions visited").font(.subheadline.weight(.medium)).foregroundStyle(.white.opacity(0.85))
                }
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            }
            ProgressView(value: Double(done), total: Double(max(total, 1)))
                .tint(Color(light: 0xB4F0F4, dark: 0x9BE3EA))
                .background(.white.opacity(0.2), in: .capsule)
                .accessibilityHidden(true)
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background { HeroGlow().clipShape(.rect(cornerRadius: Theme.Radius.hero)) }
        .heroCard()
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private var regions: some View {
        let rows = state.filtered
        if rows.isEmpty {
            ContentUnavailableView.search(text: query).padding(.top, 20)
        } else {
            LazyVStack(spacing: 0) {
                ForEach(Array(rows.enumerated()), id: \.element.region.id) { index, row in
                    RegionLine(row: row, last: index == rows.count - 1) { vm.onRegionToggled(regionId: row.region.id) }
                }
            }
            .mistCard()
        }
    }
}

/// A region: its name (bold once visited), how many cities it has, and the switch: "Mark visited"
/// outlined, or "Visited" in teal.
private struct RegionLine: View {
    let row: RegionRow
    let last: Bool
    let toggle: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 1) {
                Text(row.region.name)
                    .font(row.visited ? .body.weight(.bold) : .body)
                    .foregroundStyle(Theme.ink)
                if row.region.numCities > 0 {
                    Text(row.region.numCities == 1 ? "1 city" : "\(row.region.numCities) cities")
                        .font(.footnote).foregroundStyle(Theme.muted)
                }
            }
            Spacer(minLength: 8)
            Button(action: toggle) {
                HStack(spacing: 4) {
                    if row.visited { Image(systemName: "checkmark").font(.caption.weight(.bold)) }
                    Text(row.visited ? "Visited" : "Mark visited")
                }
                .font(.footnote.weight(.semibold))
                .foregroundStyle(row.visited ? Theme.onAccent : Theme.ink)
                .padding(.horizontal, 12)
                .frame(minHeight: 32)
                .background {
                    if row.visited {
                        Capsule().fill(Theme.accent)
                    } else {
                        Capsule().strokeBorder(Theme.glyph, lineWidth: 1)
                    }
                }
            }
            .buttonStyle(.plain)
            .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
            .accessibilityLabel(row.region.name)
            .accessibilityValue(row.visited ? "Visited" : "Not visited")
            .accessibilityHint(row.visited ? "Marks it not visited" : "Marks it visited")
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 60)
        .overlay(alignment: .bottom) {
            if !last { Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, 16) }
        }
    }
}
