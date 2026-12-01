import SwiftUI
import ComposeApp

/// The World tab, as Android's: search for a country (and the map beside it), the passport page
/// with how many countries out of all of them and the regions behind them, your stamps, then every
/// country, narrowed by region and by how far through it you are.
struct WorldView: View {
    /// Switches to the Map tab.
    let openMap: () -> Void

    @StateObject private var host = ViewModelHost()
    @State private var state = WorldUiState(isLoading: true, countries: [], filteredCountries: [], visitedCountriesCount: 0,
                                            completeCountriesCount: 0, partiallyVisitedCount: 0, totalCountriesCount: 0,
                                            selectedRegion: .all, searchQuery: "", filterMode: .all, error: nil)
    @State private var query = ""
    /// The country opened, from a stamp or a row.
    @State private var opened: Country?

    private var vm: WorldViewModel { host.owner.worldViewModel() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 10) {
                    SearchField(text: $query, prompt: "Search countries")
                    RoundFieldButton(systemImage: "map", label: "Map", action: openMap)
                }

                if state.countries.isEmpty, state.isLoading {
                    ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 120)
                } else if state.countries.isEmpty, let error = state.error {
                    ContentUnavailableView {
                        Label("Couldn't load countries", systemImage: "wifi.exclamationmark")
                    } description: {
                        Text(error)
                    } actions: {
                        Button("Try again") { vm.onRefresh() }.buttonStyle(.glassProminent)
                    }
                    .padding(.top, 60)
                } else {
                    passport.padding(.top, 16)
                    // While searching or narrowing, the stamps would only stand between the field
                    // and what it found.
                    if !narrowing, !visited.isEmpty { stamps.padding(.top, 24) }
                    regionMenu.padding(.top, 24)
                    CountSegments(
                        options: [(FilterMode.all, "All", nil), (FilterMode.complete, "Complete", nil),
                                  (FilterMode.partial, "Partial", nil), (FilterMode.notVisited, "Not visited", nil)],
                        selection: Binding(get: { state.filterMode }, set: { vm.onFilterModeChanged(filterMode: $0) })
                    )
                    .padding(.top, 12)
                    countries.padding(.top, 16)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 120)
        }
        .mistBackground()
        .navigationTitle("World")
        .navigationSubtitle(subtitle)
        .refreshable { vm.onRefresh() }
        .onChange(of: query) { _, v in vm.onSearchQueryChanged(query: v) }
        .navigationDestination(item: $opened) { CountryView(country: $0) }
        .task { for await s in vm.uiState { state = s } }
    }

    private var visited: [Country] {
        state.countries.filter { $0.numVisits > 0 }.sorted { $0.name.localizedCompare($1.name) == .orderedAscending }
    }

    private var regionsVisited: Int { state.countries.reduce(0) { $0 + Int($1.numVisits) } }

    private var narrowing: Bool {
        !query.isEmpty || state.filterMode != .all || state.selectedRegion != .all
    }

    /// "7 countries · 14 regions", with a placeholder of the same height until loaded.
    private var subtitle: String {
        guard !state.countries.isEmpty else { return "Countries and regions" }
        return "\(plural(visited.count, "country", "countries")) · \(plural(regionsVisited, "region")) visited"
    }

    // MARK: Passport

    /// The passport page: how many countries, of how many, then the regions behind them and how
    /// many countries are done or begun.
    private var passport: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .center, spacing: 14) {
                Text("\(visited.count)")
                    .font(.system(size: 72, weight: .heavy, design: .rounded))
                    .foregroundStyle(Color(light: 0xB4F0F4, dark: 0x9BE3EA))
                    .monospacedDigit()
                    .minimumScaleFactor(0.6)
                    .lineLimit(1)
                VStack(alignment: .leading, spacing: 2) {
                    Text(visited.count == 1 ? "country visited" : "countries visited")
                        .font(.title3.weight(.heavy))
                    Text("of \(state.countries.count)")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.white.opacity(0.8))
                }
            }
            Line()
                .stroke(.white.opacity(0.35), style: StrokeStyle(lineWidth: 1.5, dash: [6, 5]))
                .frame(height: 1.5)
            HStack(alignment: .top, spacing: 0) {
                figure("Regions", regionsVisited)
                figure("Complete", Int(state.completeCountriesCount))
                figure("Partial", Int(state.partiallyVisitedCount))
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background { HeroGlow().clipShape(.rect(cornerRadius: Theme.Radius.hero)) }
        .heroCard()
        .accessibilityElement(children: .combine)
    }

    private func figure(_ label: String, _ value: Int) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label.uppercased())
                .font(.caption2.weight(.bold)).tracking(0.8)
                .foregroundStyle(.white.opacity(0.75))
                .lineLimit(1).minimumScaleFactor(0.6)
            Text("\(value)").font(.title2.weight(.heavy)).monospacedDigit()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        // Three figures side by side: past this the labels broke mid-word ("COM-PLETE").
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }

    // MARK: Stamps

    private var stamps: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Your stamps").font(.title3.weight(.heavy)).foregroundStyle(Theme.ink)
                .accessibilityAddTraits(.isHeader)
            ScrollView(.horizontal) {
                LazyHStack(alignment: .top, spacing: 14) {
                    ForEach(visited, id: \.id) { country in
                        Button { opened = country } label: {
                            VStack(spacing: 6) {
                                CountryStamp(code: country.countryCode, size: 68)
                                Text(country.name)
                                    .font(.caption.weight(.medium))
                                    .foregroundStyle(Theme.ink)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.7)
                                    .frame(width: 76)
                                    .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
                            }
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(country.name)
                    }
                }
            }
            .scrollIndicators(.hidden)
            .contentMargins(.horizontal, 16, for: .scrollContent)
            .padding(.horizontal, -16)
            .scrollClipDisabled()
        }
    }

    // MARK: Countries

    private var regionMenu: some View {
        Menu {
            Picker("Region", selection: Binding(get: { state.selectedRegion }, set: { vm.onRegionSelected(region: $0) })) {
                ForEach(WorldRegion.allCases, id: \.self) { region in
                    Text(region.displayName).tag(region)
                }
            }
        } label: {
            HStack(spacing: 10) {
                Image(systemName: "line.3.horizontal.decrease").font(.subheadline.weight(.semibold))
                Text(state.selectedRegion.displayName).font(.body.weight(.medium)).lineLimit(1)
                Spacer(minLength: 8)
                Image(systemName: "chevron.up.chevron.down").font(.footnote.weight(.semibold)).foregroundStyle(Theme.muted)
            }
            .foregroundStyle(Theme.ink)
            .padding(.horizontal, 16)
            .frame(minHeight: 48)
            .mistCard(radius: 24)
        }
        .accessibilityLabel("Region, \(state.selectedRegion.displayName)")
    }

    @ViewBuilder
    private var countries: some View {
        let list = state.filteredCountries
        if list.isEmpty {
            ContentUnavailableView {
                Label("No countries match", systemImage: "globe")
            } actions: {
                Button("Show All") {
                    query = ""
                    vm.onFilterModeChanged(filterMode: .all)
                    vm.onRegionSelected(region: .all)
                }
                .buttonStyle(.glass)
            }
            .padding(.top, 20)
        } else {
            LazyVStack(spacing: 0) {
                ForEach(Array(list.enumerated()), id: \.element.id) { index, country in
                    Button { opened = country } label: {
                        CountryRow(country: country, last: index == list.count - 1)
                    }
                    .buttonStyle(.plain)
                }
            }
            .mistCard()
        }
    }
}

/// A country: its code, its name, "3 of 15 regions · Northern Europe", a chevron.
private struct CountryRow: View {
    let country: Country
    let last: Bool

    var body: some View {
        HStack(spacing: 12) {
            CountryCode(code: country.countryCode, visited: country.numVisits > 0)
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(country.name).font(.body.weight(.semibold)).foregroundStyle(Theme.ink)
                    Text(detail).font(.footnote).foregroundStyle(Theme.muted).lineLimit(2)
                }
                Spacer(minLength: 8)
                Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
            }
            .padding(.vertical, 12)
            .frame(minHeight: 64)
            .overlay(alignment: .bottom) {
                if !last { Rectangle().fill(Theme.separator).frame(height: 0.5) }
            }
        }
        .padding(.horizontal, 14)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }

    private var detail: String {
        let regions = "\(country.numVisits) of \(country.numRegions) regions"
        guard let sub = country.subregion, !sub.isEmpty else { return regions }
        return "\(regions) · \(sub)"
    }
}

/// A straight line across, for a dashed rule.
private struct Line: Shape {
    func path(in rect: CGRect) -> Path {
        Path { $0.move(to: CGPoint(x: 0, y: rect.midY)); $0.addLine(to: CGPoint(x: rect.width, y: rect.midY)) }
    }
}

extension Country: @retroactive Identifiable {}
