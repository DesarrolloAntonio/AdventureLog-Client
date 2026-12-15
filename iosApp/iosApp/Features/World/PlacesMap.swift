import SwiftUI
import MapKit
import ComposeApp

/// A place with coordinates and what its pin draws, worked out once when the places arrive rather
/// than on every redraw: reading a shared Kotlin place (its coordinates' text, name, photos and
/// category) for a thousand pins each time the map updated held up the main thread.
struct MapPin: Identifiable {
    let id: String
    let place: Location
    let coordinate: CLLocationCoordinate2D
    let look: PinLook

    static func of(_ places: [Location]) -> [MapPin] {
        places.compactMap { place in
            guard let lat = place.latitude.flatMap(Double.init), let lon = place.longitude.flatMap(Double.init) else { return nil }
            return MapPin(id: place.id, place: place, coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon),
                          look: PinLook(latitude: lat, longitude: lon, name: place.name, photo: primaryPhoto(place),
                                        icon: place.category?.icon ?? "📍"))
        }
    }
}

/// What a pin draws, to tell a moved or re-photographed place from one that only refreshed.
struct PinLook: Equatable {
    let latitude: Double
    let longitude: Double
    let name: String
    let photo: String?
    let icon: String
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
/// for each visited region and city under them. It is UIKit's `MKMapView`, not SwiftUI's `Map`:
/// MapKit groups colliding pins itself (`clusteringIdentifier`) and reuses the views of pins off
/// screen, so a thousand places pan smoothly, and a pinch that starts on a pin zooms the map.
struct PlacesMap: View {
    let pins: [MapPin]
    let satellite: Bool
    /// Where the screen asks the map to look; the user's own panning isn't written back.
    let camera: MapCameraPosition
    var regions: [MapDot] = []
    var cities: [MapDot] = []
    /// Bumped by the screen's locate button: each change centres the map on the user.
    var locate = 0
    /// The place whose card is open: its pin stands out and is never folded into a group.
    var focused: String? = nil
    /// Called when the user moves the map themselves (a pan, a pinch, a tap that zooms), so the
    /// screen can stop framing it for them.
    var onUserMove: () -> Void = {}
    let onSelect: (Location) -> Void

    /// A group too close together to come apart, listed for choosing one of its places.
    @State private var listed: [MapPin]?
    /// Why the locate button can't find the user, when location is off for the app.
    @State private var locationOff: CLAuthorizationStatus?

    var body: some View {
        NativeMap(pins: pins, regions: regions, cities: cities, satellite: satellite, camera: camera,
                  locate: locate, focused: focused, onUserMove: onUserMove, onSelect: onSelect, onList: { listed = $0 },
                  onLocationOff: { locationOff = $0 })
            // Too close together to come apart (a hotel and its spa, an address saved twice):
            // zooming framed the same street again and again, so the pin seemed stuck. It lists them.
            .confirmationDialog("\(listed?.count ?? 0) places here", isPresented: Binding(
                get: { listed != nil }, set: { if !$0 { listed = nil } }
            ), titleVisibility: .visible, presenting: listed) { pins in
                ForEach(pins) { pin in
                    Button(Self.choice(pin, among: pins)) { onSelect(pin.place) }
                }
            }
            .alert("Location is off for AdventureLog", isPresented: Binding(
                get: { locationOff != nil }, set: { if !$0 { locationOff = nil } }
            ), presenting: locationOff) { status in
                // Restricted (Screen Time, a managed phone) can't be changed from the app's settings.
                if status == .denied {
                    Button("Open Settings") {
                        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                    }
                    Button("Cancel", role: .cancel) {}
                } else {
                    Button("OK", role: .cancel) {}
                }
            } message: { status in
                Text(status == .denied
                     ? "To show where you are, allow location access in Settings."
                     : "Location access is restricted on this iPhone.")
            }
    }

    /// A listed place's name, with where it is when another place in the list shares it (an
    /// address saved twice), so the two can be told apart.
    private static func choice(_ pin: MapPin, among pins: [MapPin]) -> String {
        guard pins.contains(where: { $0.id != pin.id && $0.look.name == pin.look.name }) else { return pin.look.name }
        let line = placeLine(pin.place)
        return line.isEmpty ? pin.look.name : "\(pin.look.name) · \(line)"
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

    static func bounds(_ coordinates: [CLLocationCoordinate2D]) -> MKMapRect? {
        let rects = coordinates.map { MKMapRect(origin: MKMapPoint($0), size: MKMapSize(width: 0, height: 0)) }
        guard let first = rects.first else { return nil }
        return rects.dropFirst().reduce(first) { $0.union($1) }
    }

    /// A margin of a fifth each side, and never closer than a few streets for a single place.
    static func padded(_ rect: MKMapRect) -> MKMapRect {
        let pad = max(max(rect.width, rect.height) * 0.2, 4000)
        return rect.insetBy(dx: -pad, dy: -pad)
    }
}

private struct NativeMap: UIViewRepresentable {
    let pins: [MapPin]
    let regions: [MapDot]
    let cities: [MapDot]
    let satellite: Bool
    let camera: MapCameraPosition
    let locate: Int
    let focused: String?
    let onUserMove: () -> Void
    let onSelect: (Location) -> Void
    let onList: ([MapPin]) -> Void
    let onLocationOff: (CLAuthorizationStatus) -> Void

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> MKMapView {
        let map = MKMapView()
        map.delegate = context.coordinator
        context.coordinator.map = map
        context.coordinator.locate = locate
        context.coordinator.showUserIfAllowed()
        map.register(PinView.self, forAnnotationViewWithReuseIdentifier: PinView.reuse)
        map.register(PinView.self, forAnnotationViewWithReuseIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier)
        map.register(DotView.self, forAnnotationViewWithReuseIdentifier: DotView.reuse)
        // The compass under the floating row of buttons, not behind it.
        map.showsCompass = false
        let compass = MKCompassButton(mapView: map)
        compass.compassVisibility = .adaptive
        compass.translatesAutoresizingMaskIntoConstraints = false
        map.addSubview(compass)
        NSLayoutConstraint.activate([
            compass.topAnchor.constraint(equalTo: map.safeAreaLayoutGuide.topAnchor, constant: 108),
            compass.trailingAnchor.constraint(equalTo: map.safeAreaLayoutGuide.trailingAnchor, constant: -16),
        ])
        return map
    }

    func updateUIView(_ map: MKMapView, context: Context) {
        let coordinator = context.coordinator
        coordinator.parent = self
        if coordinator.satellite != satellite {
            coordinator.satellite = satellite
            if satellite {
                let config = MKHybridMapConfiguration(elevationStyle: .flat)
                config.pointOfInterestFilter = .excludingAll
                map.preferredConfiguration = config
            } else {
                let config = MKStandardMapConfiguration(elevationStyle: .flat)
                config.pointOfInterestFilter = .excludingAll
                map.preferredConfiguration = config
            }
        }
        coordinator.sync(pins, on: map)
        coordinator.focus(focused, on: map)
        coordinator.sync(dots: regions.map { DotAnnotation($0, key: "r\($0.id)", size: 16, tone: .teal) }
                         + cities.map { DotAnnotation($0, key: "c\($0.id)", size: 10, tone: .amber) }, on: map)
        // A camera the screen asked for, once: the user's panning since isn't undone on a redraw.
        if coordinator.camera != camera {
            coordinator.camera = camera
            if let rect = camera.rect { map.setVisibleMapRect(rect, animated: true) }
        }
        if coordinator.locate != locate {
            coordinator.locate = locate
            coordinator.centreOnUser()
        }
    }

    final class Coordinator: NSObject, MKMapViewDelegate, CLLocationManagerDelegate {
        var parent: NativeMap?
        weak var map: MKMapView?
        var satellite: Bool?
        var camera: MapCameraPosition?
        var locate = 0
        private let location = CLLocationManager()
        /// Whether a locate tap is waiting on the permission prompt, to centre once it's answered.
        private var centreWhenAllowed = false

        override init() {
            super.init()
            location.delegate = self
        }

        private var allowed: Bool {
            [.authorizedWhenInUse, .authorizedAlways].contains(location.authorizationStatus)
        }

        /// The blue dot, once the user has let the app see where they are; never asked for unprompted.
        func showUserIfAllowed() {
            map?.showsUserLocation = allowed
        }

        /// Centres the map on the user: asks first if they haven't been asked, and explains, with
        /// the way to Settings, if they said no, since iOS won't ask again.
        func centreOnUser() {
            switch location.authorizationStatus {
            case .notDetermined:
                centreWhenAllowed = true
                location.requestWhenInUseAuthorization()
            case .denied, .restricted:
                // Called from `updateUIView`, where SwiftUI drops a state change, so the alert
                // waits for the update to finish.
                let status = location.authorizationStatus
                DispatchQueue.main.async { [weak self] in self?.parent?.onLocationOff(status) }
            default:
                map?.showsUserLocation = true
                map?.setUserTrackingMode(.follow, animated: true)
            }
        }

        func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
            showUserIfAllowed()
            if centreWhenAllowed, manager.authorizationStatus != .notDetermined {
                centreWhenAllowed = false
                if allowed { map?.setUserTrackingMode(.follow, animated: true) }
            }
        }

        private var pins: [String: PinAnnotation] = [:]
        private var dots: [String: DotAnnotation] = [:]
        private var focused: String?
        /// Whether the dots show their names: only zoomed in to about a region, or a country's
        /// worth of city names would cover the map.
        private var dotLabels = false

        /// A move the user's fingers started: MapKit says nothing of who moved the map, but its
        /// gesture recognizers are under way when a pan or pinch begins one.
        func mapView(_ map: MKMapView, regionWillChangeAnimated animated: Bool) {
            let recognizers = (map.gestureRecognizers ?? []) + map.subviews.flatMap { $0.gestureRecognizers ?? [] }
            if recognizers.contains(where: { $0.state == .began || $0.state == .changed }) { userMoved() }
        }

        /// Told after the update in progress, where SwiftUI would drop a state change.
        private func userMoved() {
            DispatchQueue.main.async { [weak self] in self?.parent?.onUserMove() }
        }

        func mapView(_ map: MKMapView, regionDidChangeAnimated animated: Bool) {
            let labels = map.visibleMapRect.width < MKMapRect.world.width / 64
            guard labels != dotLabels else { return }
            dotLabels = labels
            for dot in dots.values { (map.view(for: dot) as? DotView)?.showsLabel = labels }
        }

        /// Marks the open card's pin. Its annotation goes back to MapKit afresh, since grouping is
        /// only settled when a view is handed over.
        func focus(_ id: String?, on map: MKMapView) {
            guard id != focused else { return }
            let changed = [focused, id].compactMap { $0 }.compactMap { pins[$0] }
            focused = id
            for pin in changed { pin.focused = pin.pin.id == id }
            map.removeAnnotations(changed)
            map.addAnnotations(changed)
        }

        /// Adds and removes only the pins that changed, so a refresh doesn't redraw the map.
        func sync(_ list: [MapPin], on map: MKMapView) {
            var next: [String: PinAnnotation] = [:]
            var added: [PinAnnotation] = []
            for (order, pin) in list.enumerated() where next[pin.id] == nil {
                if let old = pins[pin.id], old.pin.look == pin.look {
                    old.update(pin, order: order)
                    next[pin.id] = old
                } else {
                    let made = PinAnnotation(pin, order: order)
                    made.focused = pin.id == focused
                    next[pin.id] = made
                    added.append(made)
                }
            }
            map.removeAnnotations(pins.filter { next[$0.key] !== $0.value }.map(\.value))
            map.addAnnotations(added)
            pins = next
        }

        func sync(dots list: [DotAnnotation], on map: MKMapView) {
            var next: [String: DotAnnotation] = [:]
            var added: [DotAnnotation] = []
            for dot in list where next[dot.key] == nil {
                if let old = dots[dot.key], old.look == dot.look {
                    next[dot.key] = old
                } else {
                    next[dot.key] = dot
                    added.append(dot)
                }
            }
            map.removeAnnotations(dots.filter { next[$0.key] !== $0.value }.map(\.value))
            map.addAnnotations(added)
            dots = next
        }

        func mapView(_ map: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
            // Grouping is settled from the view handed back here: a pin must already carry its
            // clustering identifier and a priority below `.required` (the default, which MapKit
            // never groups), or every pin stays on the map.
            switch annotation {
            case let pin as PinAnnotation:
                let view = map.dequeueReusableAnnotationView(withIdentifier: PinView.reuse, for: annotation)
                view.clusteringIdentifier = pin.focused ? nil : PinView.cluster
                view.displayPriority = pin.focused ? .required : .defaultHigh
                view.zPriority = pin.focused ? .max : .defaultUnselected
                // The open place collides with nothing, so a place it shared a group with stays
                // visible beside or under it rather than vanishing until the card closes.
                view.collisionMode = pin.focused ? .none : .circle
                return view
            case is MKClusterAnnotation:
                let view = map.dequeueReusableAnnotationView(withIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier, for: annotation)
                view.clusteringIdentifier = nil
                view.displayPriority = .defaultHigh
                return view
            case is DotAnnotation:
                let view = map.dequeueReusableAnnotationView(withIdentifier: DotView.reuse, for: annotation)
                (view as? DotView)?.showsLabel = dotLabels
                return view
            default:
                return nil
            }
        }

        /// A pin opens its place; a group zooms in until it comes apart, or lists its places when
        /// they are too close together for that.
        func mapView(_ map: MKMapView, didSelect annotation: MKAnnotation) {
            map.deselectAnnotation(annotation, animated: false)
            if let pin = annotation as? PinAnnotation {
                parent?.onSelect(pin.pin.place)
            } else if let cluster = annotation as? MKClusterAnnotation {
                let members = cluster.memberAnnotations.compactMap { $0 as? PinAnnotation }.sorted { $0.order < $1.order }
                guard let rect = PlacesMap.bounds(members.map(\.coordinate)) else { return }
                let target = PlacesMap.padded(rect)
                let fitted = map.mapRectThatFits(target)
                // Places closer than a pin's width even zoomed in stay a group, so they're listed
                // on the first tap instead of after a zoom that changes nothing.
                let scale = map.bounds.width / fitted.width
                let apart = max(rect.width, rect.height) * scale >= PinView.size
                if apart, fitted.width < map.visibleMapRect.width * 0.9 {
                    userMoved()
                    map.setVisibleMapRect(target, animated: true)
                } else {
                    parent?.onList(members.map(\.pin))
                }
            }
        }
    }
}

private final class PinAnnotation: NSObject, MKAnnotation {
    private(set) var pin: MapPin
    private(set) var order: Int
    /// Whether this is the place whose card is open.
    var focused = false

    init(_ pin: MapPin, order: Int) {
        self.pin = pin
        self.order = order
    }

    var look: PinLook { pin.look }

    /// The place's latest details (for its card), where nothing it draws has changed.
    func update(_ pin: MapPin, order: Int) {
        self.pin = pin
        self.order = order
    }

    var coordinate: CLLocationCoordinate2D { pin.coordinate }
    var title: String? { look.name }
}

private final class DotAnnotation: NSObject, MKAnnotation {
    let key: String
    let coordinate: CLLocationCoordinate2D
    let title: String?
    let size: CGFloat
    let tone: Theme.Tone
    var look: [AnyHashable] { [coordinate.latitude, coordinate.longitude, size, title ?? ""] }

    init(_ dot: MapDot, key: String, size: CGFloat, tone: Theme.Tone) {
        self.key = key
        coordinate = dot.coordinate
        title = dot.name
        self.size = size
        self.tone = tone
    }
}

/// A round photo with a white ring and a small point under it, standing on its place; a group of
/// places shows its first place's photo with their number on it.
private final class PinView: MKAnnotationView {
    static let reuse = "pin"
    static let cluster = "place"
    static let size: CGFloat = 44

    private let disc = UIView()
    private let icon = UILabel()
    private let photo = UIImageView()
    private let badge = UILabel()
    private let tip = CAShapeLayer()
    private var url: String?
    private var loading: Task<Void, Never>?
    private var ringed = false

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        let size = Self.size
        frame = CGRect(x: 0, y: 0, width: size, height: size + 7)
        // The point, not the middle, stands on the place.
        centerOffset = CGPoint(x: 0, y: -frame.height / 2)
        collisionMode = .circle
        clusteringIdentifier = Self.cluster
        displayPriority = .defaultHigh

        let path = UIBezierPath()
        path.move(to: CGPoint(x: size / 2 - 6, y: size - 4))
        path.addLine(to: CGPoint(x: size / 2 + 6, y: size - 4))
        path.addLine(to: CGPoint(x: size / 2, y: size + 7))
        path.close()
        tip.path = path.cgPath
        tip.fillColor = UIColor.white.cgColor
        layer.addSublayer(tip)

        disc.frame = CGRect(x: 0, y: 0, width: size, height: size)
        disc.layer.cornerRadius = size / 2
        disc.layer.borderColor = UIColor.white.cgColor
        disc.layer.borderWidth = 3
        disc.clipsToBounds = true
        disc.backgroundColor = UIColor(Theme.accent)
        addSubview(disc)

        icon.frame = disc.bounds
        icon.textAlignment = .center
        icon.font = .preferredFont(forTextStyle: .callout)
        disc.addSubview(icon)

        photo.frame = disc.bounds
        photo.contentMode = .scaleAspectFill
        // A layer's border is drawn over its sublayers, so the white ring stays over the photo.
        disc.addSubview(photo)

        badge.font = UIFontMetrics(forTextStyle: .caption2).scaledFont(for: .monospacedDigitSystemFont(ofSize: 11, weight: .bold))
        badge.adjustsFontForContentSizeCategory = true
        badge.textColor = .white
        badge.textAlignment = .center
        badge.backgroundColor = UIColor(Theme.accent)
        badge.layer.borderColor = UIColor.white.cgColor
        badge.layer.borderWidth = 2
        badge.clipsToBounds = true
        addSubview(badge)

        layer.shadowColor = UIColor.black.cgColor
        layer.shadowOpacity = 0.25
        layer.shadowRadius = 4
        layer.shadowOffset = CGSize(width: 0, height: 2)
        layer.shadowPath = UIBezierPath(ovalIn: disc.frame).cgPath

        // The open card's ring is a fixed colour on a layer: it is resolved again when the app
        // switches between light and dark.
        registerForTraitChanges([UITraitUserInterfaceStyle.self]) { (view: PinView, _: UITraitCollection) in
            view.highlight(view.ringed)
        }
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func prepareForReuse() {
        super.prepareForReuse()
        loading?.cancel()
        loading = nil
        url = nil
        photo.image = nil
    }

    override func prepareForDisplay() {
        super.prepareForDisplay()
        let place: PinAnnotation?
        let count: Int
        if let cluster = annotation as? MKClusterAnnotation {
            let members = cluster.memberAnnotations.compactMap { $0 as? PinAnnotation }
            place = members.min { $0.order < $1.order }
            count = members.count
            accessibilityLabel = "\(count) places"
            accessibilityHint = "Zooms in, or lists them when they're too close together"
        } else {
            place = annotation as? PinAnnotation
            count = 1
            accessibilityLabel = place?.look.name
            accessibilityHint = nil
        }
        isAccessibilityElement = true
        accessibilityTraits = .button
        highlight(count == 1 && place?.focused == true)
        icon.text = place?.look.icon
        badge.isHidden = count < 2
        if count > 1 {
            badge.text = "\(count)"
            // At least 20 points, and as big as large text sizes need.
            let text = badge.intrinsicContentSize
            let height = max(20, text.height + 4), width = max(height, text.width + 10)
            badge.frame = CGRect(x: Self.size + 8 - width, y: -6, width: width, height: height)
            badge.layer.cornerRadius = height / 2
        }
        show(place?.look.photo)
    }

    /// The open card's pin: a quarter bigger, ringed and pointed in the accent colour, its point
    /// still on the place.
    private func highlight(_ on: Bool) {
        ringed = on
        let scale: CGFloat = on ? 1.25 : 1
        transform = CGAffineTransform(scaleX: scale, y: scale)
        centerOffset = CGPoint(x: 0, y: -bounds.height * scale / 2)
        let ring = on ? UIColor(Theme.accent).resolvedColor(with: traitCollection) : .white
        disc.layer.borderColor = ring.cgColor
        disc.layer.borderWidth = on ? 4 : 3
        tip.fillColor = ring.cgColor
        if on { accessibilityTraits.insert(.selected) } else { accessibilityTraits.remove(.selected) }
    }

    private func show(_ url: String?) {
        guard url != self.url else { return }
        loading?.cancel()
        self.url = url
        photo.image = nil
        guard let url, !url.isEmpty else { return }
        let pixels = Int(Self.size * traitCollection.displayScale)
        if let cached = PhotoLoader.cached(url, pixels: pixels) { photo.image = cached; return }
        loading = Task { @MainActor [weak self] in
            let image = await PhotoLoader.load(url, pixels: pixels)
            guard let self, !Task.isCancelled, self.url == url else { return }
            self.photo.image = image
        }
    }
}

/// A visited region or city: a coloured dot in a white ring, quieter than a place's photo, with
/// its name under it once the map is zoomed in. It sits under the pins, is never grouped with them,
/// and takes no part in MapKit's collisions, so it never hides a pin next to it.
private final class DotView: MKAnnotationView {
    static let reuse = "dot"

    private let disc = UIView()
    private let label = UILabel()

    /// Whether the name shows under the dot.
    var showsLabel = false {
        didSet { label.isHidden = !showsLabel }
    }

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        isEnabled = false
        collisionMode = .none
        zPriority = .min

        disc.layer.borderColor = UIColor.white.cgColor
        disc.layer.borderWidth = 2
        disc.layer.shadowColor = UIColor.black.cgColor
        disc.layer.shadowOpacity = 0.2
        disc.layer.shadowRadius = 2
        disc.layer.shadowOffset = CGSize(width: 0, height: 1)
        addSubview(disc)

        label.font = UIFontMetrics(forTextStyle: .caption2).scaledFont(for: .systemFont(ofSize: 11, weight: .semibold))
        label.textColor = .label
        label.textAlignment = .center
        label.isHidden = true
        // A halo in the map's own background colour keeps the name legible over roads and water.
        label.layer.shadowOpacity = 1
        label.layer.shadowRadius = 1.5
        label.layer.shadowOffset = .zero
        addSubview(label)

        registerForTraitChanges([UITraitUserInterfaceStyle.self]) { (view: DotView, _: UITraitCollection) in
            view.label.layer.shadowColor = UIColor.systemBackground.resolvedColor(with: view.traitCollection).cgColor
        }
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func prepareForDisplay() {
        super.prepareForDisplay()
        guard let dot = annotation as? DotAnnotation else { return }
        frame = CGRect(x: 0, y: 0, width: dot.size, height: dot.size)
        disc.frame = bounds
        disc.layer.cornerRadius = dot.size / 2
        disc.layer.shadowPath = UIBezierPath(ovalIn: bounds).cgPath
        disc.backgroundColor = UIColor(dot.tone.ink)
        label.text = dot.title
        label.layer.shadowColor = UIColor.systemBackground.resolvedColor(with: traitCollection).cgColor
        let text = label.sizeThatFits(CGSize(width: 160, height: CGFloat.greatestFiniteMagnitude))
        let width = min(text.width, 160)
        label.frame = CGRect(x: (dot.size - width) / 2, y: dot.size + 2, width: width, height: text.height)
        accessibilityLabel = dot.title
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
