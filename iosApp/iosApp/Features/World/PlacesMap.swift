import SwiftUI
import MapKit
import ComposeApp

/// A place with coordinates, worked out once when the places arrive rather than on every redraw:
/// reading a shared Kotlin place and parsing its latitude and longitude text, for a thousand pins
/// each time the map settled, held up the main thread.
struct MapPin: Identifiable {
    let id: String
    let place: Location
    let coordinate: CLLocationCoordinate2D

    static func of(_ places: [Location]) -> [MapPin] {
        places.compactMap { place in
            guard let lat = place.latitude.flatMap(Double.init), let lon = place.longitude.flatMap(Double.init) else { return nil }
            return MapPin(id: place.id, place: place, coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon))
        }
    }
}

/// A visited region or city's dot, with its coordinates read once.
struct MapDot: Identifiable {
    let id: Int
    let name: String
    let coordinate: CLLocationCoordinate2D

    static func of(_ regions: [VisitedRegion]) -> [MapDot] {
        regions.compactMap { r in
            guard let lat = r.latitude?.doubleValue, let lon = r.longitude?.doubleValue else { return nil }
            return MapDot(id: Int(r.id), name: r.name, coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon))
        }
    }

    static func of(_ cities: [VisitedCity]) -> [MapDot] {
        cities.compactMap { c in
            guard let lat = c.latitude?.doubleValue, let lon = c.longitude?.doubleValue else { return nil }
            return MapDot(id: Int(c.id), name: c.name, coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon))
        }
    }
}

/// The places on a map: one photo pin per place that has coordinates, and, when asked for, a dot
/// for each visited region and city under them. Only what is on screen, or a screen's width
/// beyond it, is drawn: zoomed in on a city, every place elsewhere in the world was a pin of its
/// own, and a thousand SwiftUI annotations ground panning to a halt.
struct PlacesMap: View {
    let pins: [MapPin]
    let satellite: Bool
    @Binding var camera: MapCameraPosition
    var regions: [MapDot] = []
    var cities: [MapDot] = []
    let onSelect: (Location) -> Void

    /// What the map shows now, for grouping the pins; nil until it first settles.
    @State private var region: MKCoordinateRegion?
    /// A group too close together to come apart, listed for choosing one of its places.
    @State private var listed: Cluster?

    /// Until the map first settles, the pins are grouped as if it showed the whole world.
    private var shown: MKCoordinateRegion {
        region ?? MKCoordinateRegion(center: CLLocationCoordinate2D(latitude: 0, longitude: 0),
                                     span: MKCoordinateSpan(latitudeDelta: 180, longitudeDelta: 360))
    }

    var body: some View {
        let shown = shown
        let groups = clusters(in: shown)
        MapReader { proxy in
            Map(position: $camera) {
                ForEach(cities.filter { Self.isNear($0.coordinate, shown) }) { city in
                    Annotation(city.name, coordinate: city.coordinate) {
                        LayerDot(tone: .amber, size: 10).allowsHitTesting(false)
                    }
                }
                ForEach(regions.filter { Self.isNear($0.coordinate, shown) }) { region in
                    Annotation(region.name, coordinate: region.coordinate) {
                        LayerDot(tone: .teal, size: 16).allowsHitTesting(false)
                    }
                }
                ForEach(groups) { cluster in
                    let first = cluster.pins[0].place
                    Annotation(first.name, coordinate: cluster.center, anchor: .bottom) {
                        // Pins take no touches: a pinch or pan that began on a pin was the pin's,
                        // and the map wouldn't zoom. Taps reach the pin through the map's own tap.
                        PhotoPin(place: first, count: cluster.pins.count)
                            .allowsHitTesting(false)
                            .accessibilityElement(children: .ignore)
                            .accessibilityLabel(cluster.pins.count == 1 ? first.name : "\(cluster.pins.count) places")
                            .accessibilityAddTraits(.isButton)
                            .accessibilityAction { activate(cluster) }
                    }
                    .annotationTitles(.hidden)
                }
            }
            .onTapGesture { point in
                if let cluster = hit(point, in: groups, proxy: proxy) { activate(cluster) }
            }
        }
        .onMapCameraChange(frequency: .onEnd) { region = $0.region }
        .mapStyle(satellite ? .hybrid(pointsOfInterest: .excludingAll) : .standard(pointsOfInterest: .excludingAll))
        .mapControls { MapCompass() }
        // Too close together to come apart (a hotel and its spa, an address saved twice):
        // zooming framed the same street again and again, so the pin seemed stuck. It lists them.
        .confirmationDialog("\(listed?.pins.count ?? 0) places here", isPresented: Binding(
            get: { listed != nil }, set: { if !$0 { listed = nil } }
        ), titleVisibility: .visible, presenting: listed) { cluster in
            ForEach(cluster.pins) { pin in
                Button(pin.place.name) { onSelect(pin.place) }
            }
        }
    }

    /// A pin's place opens; a group zooms in until it comes apart, or lists its places.
    private func activate(_ cluster: Cluster) {
        if cluster.pins.count == 1 { onSelect(cluster.pins[0].place) }
        else if comesApart(cluster) { zoom(into: cluster) }
        else { listed = cluster }
    }

    /// The pin under a tap: a pin stands above its point, 44 points of photo and a small tip, so
    /// the tap is matched against that box, with a little slack, topmost (drawn last) first.
    private func hit(_ point: CGPoint, in groups: [Cluster], proxy: MapProxy) -> Cluster? {
        groups.last { cluster in
            guard let anchor = proxy.convert(cluster.center, to: .local) else { return false }
            return abs(point.x - anchor.x) <= 28 && point.y <= anchor.y + 6 && point.y >= anchor.y - 58
        }
    }

    /// A camera over the pins. `.automatic` is worked out once, from the first page.
    ///
    /// Places on several continents (Peru to Japan) span more than a phone's map can show, and
    /// MapKit drops a camera it can't honour. Then the camera frames the biggest group instead,
    /// the places within about a continent of each other, and the rest are a pan away.
    static func fit(_ all: [CLLocationCoordinate2D], in viewport: MapViewport) -> MapCameraPosition {
        guard !all.isEmpty else { return .automatic }
        if let rect = bounds(all), rect.width <= MKMapRect.world.width * 0.3 { return .rect(viewport.frame(padded(rect))) }
        let near: (CLLocationCoordinate2D, CLLocationCoordinate2D) -> Bool = {
            abs($0.latitude - $1.latitude) < 30 && abs($0.longitude - $1.longitude) < 40
        }
        let neighbours = { (a: CLLocationCoordinate2D) in all.reduce(0) { near(a, $1) ? $0 + 1 : $0 } }
        let busiest = all.max { neighbours($0) < neighbours($1) }!
        return bounds(all.filter { near(busiest, $0) }).map { .rect(viewport.frame(padded($0))) } ?? .automatic
    }

    private static func bounds(_ coordinates: [CLLocationCoordinate2D]) -> MKMapRect? {
        let rects = coordinates.map { MKMapRect(origin: MKMapPoint($0), size: MKMapSize(width: 0, height: 0)) }
        guard let first = rects.first else { return nil }
        return rects.dropFirst().reduce(first) { $0.union($1) }
    }

    /// A margin of a fifth each side, and never closer than a few streets for a single place.
    private static func padded(_ rect: MKMapRect) -> MKMapRect {
        let pad = max(max(rect.width, rect.height) * 0.2, 4000)
        return rect.insetBy(dx: -pad, dy: -pad)
    }

    /// Whether a point is on screen or within half a screen of it, so a short pan finds its pins
    /// already there; across the date line too.
    private static func isNear(_ point: CLLocationCoordinate2D, _ region: MKCoordinateRegion) -> Bool {
        guard region.span.longitudeDelta < 180 else { return true }
        var lon = abs(point.longitude - region.center.longitude).truncatingRemainder(dividingBy: 360)
        if lon > 180 { lon = 360 - lon }
        return lon <= region.span.longitudeDelta && abs(point.latitude - region.center.latitude) <= region.span.latitudeDelta
    }

    fileprivate struct Cluster: Identifiable { let id: String; let center: CLLocationCoordinate2D; let pins: [MapPin] }
    private struct Cell: Hashable { let x: Int; let y: Int }

    /// Places close together on screen as one pin with their number on it, as Android and the web
    /// cluster: two hundred photos over one country were a blob. The screen is cut into a grid
    /// about a pin and a half wide; zooming in splits the groups.
    private func clusters(in region: MKCoordinateRegion) -> [Cluster] {
        guard region.span.longitudeDelta > 0, region.span.latitudeDelta > 0 else { return [] }
        let cellLon = region.span.longitudeDelta / 6, cellLat = region.span.latitudeDelta / 11
        var cells: [Cell: [MapPin]] = [:]
        var order: [Cell] = []
        for pin in pins where Self.isNear(pin.coordinate, region) {
            let cell = Cell(x: Int(floor(pin.coordinate.longitude / cellLon)), y: Int(floor(pin.coordinate.latitude / cellLat)))
            if cells[cell] == nil { order.append(cell) }
            cells[cell, default: []].append(pin)
        }
        return order.map { cell in
            let items = cells[cell]!
            let lat = items.reduce(0) { $0 + $1.coordinate.latitude } / Double(items.count)
            let lon = items.reduce(0) { $0 + $1.coordinate.longitude } / Double(items.count)
            // Keyed by its first place, so a pin keeps its identity while the map moves.
            return Cluster(id: items.count == 1 ? items[0].id : "c-" + items[0].id,
                           center: CLLocationCoordinate2D(latitude: lat, longitude: lon), pins: items)
        }
    }

    /// Whether framing a group's places (what a tap on it does) would split it: the map has to
    /// zoom in, and the places have to end up more than a grid cell apart. Framing never comes
    /// closer than a few streets, so places a few doors apart stay one pin however often it's tapped.
    private func comesApart(_ cluster: Cluster) -> Bool {
        guard let region, let rect = Self.bounds(cluster.pins.map(\.coordinate)) else { return true }
        let target = Self.padded(rect)
        // MapKit fits the rect inside a portrait map, so the view is at least as tall as the phone.
        let width = max(target.width, target.height * 0.46), height = width / 0.46
        let now = region.span.longitudeDelta / 360 * MKMapRect.world.width
        return width < now * 0.9 && (rect.width > width / 6 || rect.height > height / 11)
    }

    /// Frames a group's places, close enough that they come apart.
    private func zoom(into cluster: Cluster) {
        guard let rect = Self.bounds(cluster.pins.map(\.coordinate)) else { return }
        withAnimation { camera = .rect(Self.padded(rect)) }
    }
}

/// A visited region or city: a coloured dot in a white ring, quieter than a place's photo.
private struct LayerDot: View {
    let tone: Theme.Tone
    let size: CGFloat

    var body: some View {
        Circle().fill(tone.ink)
            .frame(width: size, height: size)
            .overlay(Circle().stroke(.white, lineWidth: 2))
            .shadow(color: .black.opacity(0.2), radius: 2, y: 1)
    }
}

/// A round photo with a white ring and a small point under it.
struct PhotoPin: View {
    let place: Location
    /// How many places the pin stands for, when it is a group of them.
    var count: Int = 1

    var body: some View {
        VStack(spacing: -3) {
            RemoteImage(url: primaryPhoto(place), thumbnail: 44) {
                Circle().fill(Theme.accent).overlay(Text(place.category?.icon ?? "📍").font(.callout))
            }
            .frame(width: 44, height: 44)
            .clipShape(.circle)
            .overlay(Circle().stroke(.white, lineWidth: 3))
            .overlay(alignment: .topTrailing) {
                if count > 1 {
                    Text("\(count)")
                        .font(.caption2.weight(.bold)).monospacedDigit()
                        .foregroundStyle(.white)
                        .padding(.horizontal, 5)
                        .frame(minWidth: 20, minHeight: 20)
                        .background(Capsule().fill(Theme.accent))
                        .overlay(Capsule().stroke(.white, lineWidth: 2))
                        .offset(x: 8, y: -6)
                }
            }
            Image(systemName: "triangle.fill")
                .font(.system(size: 9))
                .foregroundStyle(.white)
                .rotationEffect(.degrees(180))
        }
        .shadow(color: .black.opacity(0.25), radius: 4, y: 2)
    }
}

/// The map's size and the bands its overlays cover. MapKit fits a camera rect to the whole map,
/// ignoring safe-area padding once the map ignores the safe area, so the rect is grown here until
/// the pins land in the uncovered middle.
struct MapViewport {
    var size = CGSize(width: 402, height: 874)
    var top: CGFloat = 126
    var bottom: CGFloat = 520

    /// A rect of the map's own shape that puts [content] in the band between top and bottom.
    func frame(_ content: MKMapRect) -> MKMapRect {
        let visible = max(size.height - top - bottom, 1)
        let scale = max(content.width / size.width, content.height / visible)
        let width = size.width * scale, height = size.height * scale
        return MKMapRect(
            x: content.midX - width / 2,
            y: content.midY - (top + visible / 2) * scale,
            width: width,
            height: height
        )
    }
}
