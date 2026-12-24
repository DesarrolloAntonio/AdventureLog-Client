import SwiftUI
import MapKit
import ComposeApp

/// The Map tab, as Android's: every place on the map, framed on the biggest group; a pin opens
/// its card, and the card its place. The map runs under the status bar with no navigation bar
/// over it; its two controls float where the bar would be.
struct MapScreen: View {
    @StateObject private var host = ViewModelHost()
    /// Nil until the shared map state first arrives (Swift can't build its defaults).
    @State private var state: MapUiState?
    @State private var selected: Location?
    /// The pin tapped last: its card, with the place and the way there, as on Android.
    @State private var focused: Location?
    @State private var showFilters = false
    @State private var satellite = false
    /// Bumped by the locate button; the map centres on the user each time it changes.
    @State private var locate = 0
    @State private var camera: MapCameraPosition = .automatic
    @State private var viewport = MapViewport()
    /// Every place with coordinates, not a page of them, with the shared filters' choice of pins.
    /// Worked out when the shared state changes, not on every redraw.
    @State private var pins: [MapPin] = []
    /// Every place, filtered or not, for framing the map.
    @State private var everywhere: [MapPin] = []
    /// Whether the user has moved the map themselves: from then on the places arriving or changing
    /// leave the camera where they put it.
    @State private var userMoved = false
    @State private var regions: [MapDot] = []
    @State private var cities: [MapDot] = []

    private var vm: MapViewModel { host.owner.mapViewModel() }

    /// Filters away from "everything", for the button's look: layers only add, so they don't count.
    private var narrowed: Bool {
        guard let f = state?.filters else { return false }
        return !f.showVisited || !f.showPlanned || !f.selectedCategories.isEmpty
    }

    var body: some View {
        GeometryReader { geo in
            PlacesMap(pins: pins, satellite: satellite, camera: camera, regions: regions, cities: cities, locate: locate, focused: focused?.id,
                      onUserMove: { userMoved = true }) { place in
                withAnimation(.snappy) { focused = place }
            }
                .ignoresSafeArea()
                .overlay(alignment: .bottom) {
                    if let focused {
                        PinCard(place: focused, open: { selected = focused }, close: { withAnimation(.snappy) { self.focused = nil } })
                            .padding(.horizontal, 16)
                            // Above the floating tab bar.
                            .padding(.bottom, 8)
                            .transition(.move(edge: .bottom).combined(with: .opacity))
                    }
                }
                .overlay {
                    // Without it a map that failed to load looked like one with no places on it.
                    if let error = state?.error {
                        ContentUnavailableView {
                            Label("Couldn't load your places", systemImage: "wifi.exclamationmark")
                        } description: {
                            Text(error)
                        } actions: {
                            Button("Try again") { vm.refresh() }.buttonStyle(.glassProminent)
                        }
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.vertical, 24)
                        .glassEffect(.regular, in: .rect(cornerRadius: 28))
                        .padding(.horizontal, 32)
                    }
                }
                .overlay(alignment: .top) {
                    // The bar's row: the filters on the left, the map style on the right, and under
                    // it the way back to where the user is.
                    ZStack(alignment: .top) {
                        HStack(alignment: .top) {
                            Button { showFilters = true } label: {
                                Image(systemName: narrowed ? "line.3.horizontal.decrease.circle.fill" : "line.3.horizontal.decrease")
                                    .font(.system(size: 17, weight: .semibold))
                                    .frame(width: 44, height: 44)
                            }
                            .glassEffect(.regular.interactive(), in: .circle)
                            .tint(narrowed ? Theme.accent : .primary)
                            .accessibilityLabel(narrowed ? "Map filters, on" : "Map filters")
                            Spacer()
                            VStack(spacing: 8) {
                                Button { satellite.toggle() } label: {
                                    Image(systemName: satellite ? "map" : "globe.europe.africa")
                                        .font(.system(size: 17, weight: .semibold))
                                        .frame(width: 44, height: 44)
                                }
                                .glassEffect(.regular.interactive(), in: .circle)
                                .tint(.primary)
                                .accessibilityLabel(satellite ? "Standard map" : "Satellite map")
                                Button { userMoved = true; locate += 1 } label: {
                                    Image(systemName: "location")
                                        .font(.system(size: 17, weight: .semibold))
                                        .frame(width: 44, height: 44)
                                }
                                .glassEffect(.regular.interactive(), in: .circle)
                                .tint(.primary)
                                .accessibilityLabel("My location")
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                }
                .onChange(of: geo.size, initial: true) {
                    viewport = MapViewport(
                        size: CGSize(width: geo.size.width, height: geo.size.height + geo.safeAreaInsets.top + geo.safeAreaInsets.bottom),
                        // The floating row, plus a pin's height: a pin stands above its point.
                        top: geo.safeAreaInsets.top + 44 + 52,
                        bottom: geo.safeAreaInsets.bottom + 8
                    )
                }
        }
        // No bar over the map: it laid a blurred band with a hard edge across it.
        .toolbarVisibility(.hidden, for: .navigationBar)
        .navigationDestination(item: $selected) { PlaceView(placeId: $0.id, name: $0.name, subtitle: whereabouts($0)) }
        .sheet(isPresented: $showFilters) { if let state { MapFiltersSheet(vm: vm, state: state) } }
        .task {
            for await s in vm.uiState {
                state = s
                pins = MapPin.of(MapUiStateKt.mapMarkers(s.locations, filters: s.filters))
                everywhere = MapPin.of(s.locations)
                regions = s.filters.showRegions ? MapDot.of(s.visitedRegions) : []
                cities = s.filters.showCities ? MapDot.of(s.visitedCities) : []
                // A card for a place the filters took off the map, or that was deleted, goes with it.
                if let focused, !pins.contains(where: { $0.id == focused.id }) {
                    withAnimation(.snappy) { self.focused = nil }
                }
            }
        }
        .onAppear { vm.onShown() }
        // A place saved or deleted anywhere moves, adds or takes away a pin.
        .onReceive(NotificationCenter.default.publisher(for: .placeSaved)) { _ in vm.refresh() }
        // Framed on every place, not the filtered ones: a filter shouldn't swing the map around.
        .task(id: everywhere.map(\.id)) {
            guard !everywhere.isEmpty, !userMoved else { return }
            // Set once the map is on screen: a camera given before it has laid out is dropped.
            try? await Task.sleep(for: .milliseconds(400))
            guard !userMoved else { return }
            withAnimation { camera = PlacesMap.fit(everywhere.map(\.coordinate), in: viewport) }
        }
    }
}

/// A tapped pin's place, as Android's map card: its photo, name and where it is, then Open and
/// Directions, which hands the spot to Maps.
private struct PinCard: View {
    let place: Location
    let open: () -> Void
    let close: () -> Void
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                RemoteImage(url: primaryPhoto(place), thumbnail: 56) {
                    Theme.Tone.mint.fill.overlay(Text(place.category?.icon ?? "📍"))
                }
                .frame(width: 56, height: 56)
                .clipShape(.rect(cornerRadius: 14, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text(place.name).font(.headline).foregroundStyle(Theme.ink).lineLimit(2)
                    let whereText = whereabouts(place)
                    if !whereText.isEmpty { Text(whereText).font(.subheadline).foregroundStyle(Theme.muted).lineLimit(1) }
                }
                Spacer(minLength: 4)
                Button(action: close) {
                    Image(systemName: "xmark").font(.footnote.weight(.bold)).frame(width: 30, height: 30)
                }
                .buttonStyle(.glass)
                .buttonBorderShape(.circle)
                .accessibilityLabel("Close")
            }
            // Side by side, the labels shrinking a little rather than "Directions" breaking in two
            // or being cut short; stacked at the accessibility sizes, where shrinking isn't enough.
            let row = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(spacing: 10)) : AnyLayout(HStackLayout(spacing: 10))
            row { openButton; directionsButton }
                .controlSize(.large)
        }
        .padding(14)
        .glassEffect(.regular, in: .rect(cornerRadius: 24))
    }

    private var openButton: some View {
        Button(action: open) {
            Label("Open", systemImage: "info.circle").lineLimit(1).minimumScaleFactor(0.7).frame(maxWidth: .infinity)
        }
        .buttonStyle(.glass)
    }

    private var directionsButton: some View {
        Button(action: directions) {
            Label("Directions", systemImage: "arrow.triangle.turn.up.right.diamond").lineLimit(1).minimumScaleFactor(0.7).frame(maxWidth: .infinity)
        }
        .buttonStyle(.glassProminent)
        .tint(Theme.accent)
        .disabled(coordinate == nil)
    }

    private var coordinate: CLLocationCoordinate2D? {
        guard let lat = place.latitude.flatMap(Double.init), let lon = place.longitude.flatMap(Double.init) else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lon)
    }

    /// Maps, with the route from here already asked for.
    private func directions() {
        guard let coordinate else { return }
        let item = MKMapItem(location: CLLocation(latitude: coordinate.latitude, longitude: coordinate.longitude), address: nil)
        item.name = place.name
        item.openInMaps(launchOptions: [MKLaunchOptionsDirectionsModeKey: MKLaunchOptionsDirectionsModeDefault])
    }
}
