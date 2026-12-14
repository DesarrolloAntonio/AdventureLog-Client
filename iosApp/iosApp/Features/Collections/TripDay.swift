import SwiftUI
import MapKit
import ComposeApp

/// The days of a trip as a bar: Trip first (what belongs to no one day), then one pill per day.
/// The day picked fills in teal, as the view picked above it does.
struct TripDayBar: View {
    let days: [ItineraryDay]
    /// 0 is Trip; any other number is that day.
    @Binding var selection: Int

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    pill(0) { Label("Trip", systemImage: "list.bullet") }
                    ForEach(days, id: \.dayNumber) { day in
                        pill(Int(day.dayNumber)) { Text(TripDayDates.date(day).formatted(.dateTime.weekday(.abbreviated).day())) }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 2)
            }
            .padding(.horizontal, -16)
            .onAppear { proxy.scrollTo(selection, anchor: .center) }
        }
    }

    private func pill<Content: View>(_ value: Int, @ViewBuilder _ content: () -> Content) -> some View {
        let on = selection == value
        return Button { selection = value } label: {
            content()
                .font(.subheadline.weight(on ? .bold : .medium))
                .lineLimit(1)
                .padding(.horizontal, 14)
                .frame(minHeight: 38)
                .foregroundStyle(on ? Theme.onAccent : Theme.ink)
                .background {
                    if on { Capsule().fill(Theme.accent) } else if value == 0 { Capsule().fill(.clear).glassEffect(.regular, in: .capsule) }
                }
                .contentShape(.capsule)
        }
        .buttonStyle(.plain)
        .id(value)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// One day of a trip, as Claude Design's 2a draws it: the stay opens and closes the day, the
/// places are numbered stops with their photo and the time of the visit, the drive between two
/// of them is worked out on the phone, journeys and notes are cards read whole. The last row adds
/// something to the day.
struct TripDay<RowMenu: View, AddMenu: View>: View {
    let day: ItineraryDay
    let collection: ComposeApp.Collection
    let open: (ItineraryItem) -> Void
    let editStay: (Lodging) -> Void
    let findNearby: () -> Void
    @ViewBuilder let rowMenu: (ItineraryItem) -> RowMenu
    @ViewBuilder let addMenu: () -> AddMenu
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let date = TripDayDates.date(day)
        let rows = DayRows.build(day: day, collection: collection)
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(day.name.isEmpty ? date.formatted(.dateTime.weekday(.wide).day().month(.wide)) : day.name)
                    .font(.title2.weight(.heavy)).foregroundStyle(Theme.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityAddTraits(.isHeader)
                Text(day.name.isEmpty ? "Day \(day.dayNumber)" : "Day \(day.dayNumber) · \(date.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated)))")
                    .font(.footnote.weight(.medium)).foregroundStyle(Theme.muted)
            }
            .padding(.bottom, 12)

            ForEach(Array(rows.enumerated()), id: \.element.id) { index, row in
                rail(row, first: index == 0, last: index == rows.count - 1)
            }

            Menu { addMenu() } label: {
                railed(node: AnyView(node(systemImage: "plus", fill: Theme.accent.opacity(0.13), ink: Theme.accent)), nodeTop: 10,
                       lineTop: !rows.isEmpty, lineBottom: false) {
                    Text("Add to \(date.formatted(.dateTime.weekday(.wide).day()))")
                        .font(.callout.weight(.semibold)).foregroundStyle(Theme.accent)
                        .frame(maxWidth: .infinity, minHeight: 46, alignment: .leading)
                        .padding(.horizontal, 14)
                        .overlay {
                            RoundedRectangle(cornerRadius: 16, style: .continuous)
                                .strokeBorder(Theme.accent.opacity(0.4), style: StrokeStyle(lineWidth: 1.5, dash: [5, 4]))
                        }
                        .contentShape(.rect)
                }
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: Rows

    @ViewBuilder
    private func rail(_ row: DayRows.Row, first: Bool, last: Bool) -> some View {
        switch row.kind {
        case let .stay(stay, kicker, pill):
            Button { editStay(stay) } label: {
                railed(node: AnyView(stayNode), nodeTop: 9, lineTop: !first, lineBottom: true) {
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 1) {
                            Text(kicker).font(.caption.weight(.bold)).tracking(0.6).foregroundStyle(Theme.muted)
                            Text(stay.name).font(.callout.weight(.semibold)).foregroundStyle(Theme.ink)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        if let pill {
                            Text(pill.text).font(.caption.weight(.bold))
                                .padding(.horizontal, 10).frame(minHeight: 26)
                                .foregroundStyle(pill.leaving ? Color(light: 0xB5503C, dark: 0xF2A38D) : Theme.accent)
                                .background(pill.leaving ? Color(light: 0xB5503C, dark: 0xF2A38D).opacity(0.14) : Theme.accent.opacity(0.13), in: .capsule)
                        }
                    }
                    .frame(minHeight: 44)
                    .padding(.bottom, 6)
                    .contentShape(.rect)
                }
            }
            .buttonStyle(.plain)
            .contextMenu { if let item = row.item { rowMenu(item) } }
        case let .leg(from, to):
            railed(node: nil, nodeTop: 0, lineTop: true, lineBottom: true) { LegRow(from: from, to: to) }
        case let .stop(number, place, visit):
            Button { if let item = row.item { open(item) } } label: {
                railed(node: AnyView(numberNode(number)), nodeTop: typeSize.isAccessibilitySize ? 8 : 19, lineTop: !first, lineBottom: true) {
                    StopCard(place: place, visit: visit).padding(.bottom, 6)
                }
            }
            .buttonStyle(.plain)
            .contextMenu { if let item = row.item { rowMenu(item) } }
        case let .journey(journey):
            Button { if let item = row.item { open(item) } } label: {
                railed(node: AnyView(node(systemImage: TripDayDates.symbol(journey.type), fill: Theme.accent.opacity(0.13), ink: Theme.accent)), nodeTop: 12,
                       lineTop: !first, lineBottom: true) {
                    JourneyCard(journey: journey).padding(.bottom, 14)
                }
            }
            .buttonStyle(.plain)
            .contextMenu { if let item = row.item { rowMenu(item) } }
        case let .note(note, tone):
            Button { if let item = row.item { open(item) } } label: {
                railed(node: AnyView(node(systemImage: "doc.text", fill: tone.line, ink: Theme.ink)), nodeTop: 12, lineTop: !first, lineBottom: true) {
                    NoteCard(note: note, tone: tone).padding(.bottom, 14)
                }
            }
            .buttonStyle(.plain)
            .contextMenu { if let item = row.item { rowMenu(item) } }
        case let .list(list):
            Button { if let item = row.item { open(item) } } label: {
                railed(node: AnyView(node(systemImage: "checklist", fill: Theme.accent.opacity(0.13), ink: Theme.accent)), nodeTop: 12,
                       lineTop: !first, lineBottom: true) {
                    ListCard(list: list).padding(.bottom, 14)
                }
            }
            .buttonStyle(.plain)
            .contextMenu { if let item = row.item { rowMenu(item) } }
        case .empty:
            railed(node: nil, nodeTop: 0, lineTop: false, lineBottom: false) { emptyCard.padding(.bottom, 14) }
        }
    }

    /// A row hung on the day's line: the line down the left, the row's mark on it, then the row.
    private func railed<Content: View>(node: AnyView?, nodeTop: CGFloat, lineTop: Bool, lineBottom: Bool,
                                       @ViewBuilder _ content: () -> Content) -> some View {
        HStack(alignment: .top, spacing: 10) {
            ZStack(alignment: .top) {
                VStack(spacing: 0) {
                    Rectangle().fill(lineTop ? Theme.accent.opacity(0.28) : .clear).frame(width: 2, height: nodeTop + 13)
                    Rectangle().fill(lineBottom ? Theme.accent.opacity(0.28) : .clear).frame(width: 2).frame(maxHeight: .infinity)
                }
                if let node { node.padding(.top, nodeTop) }
            }
            .frame(width: 28)
            content().frame(maxWidth: .infinity, alignment: .leading)
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private var stayNode: some View {
        Image(systemName: "bed.double.fill").font(.system(size: 11, weight: .bold)).foregroundStyle(.white)
            .frame(width: 26, height: 26)
            .background(Theme.accent, in: .rect(cornerRadius: 9, style: .continuous))
            .background(TripDayDates.halo.padding(-3).clipShape(.rect(cornerRadius: 12, style: .continuous)))
    }

    private func numberNode(_ n: Int) -> some View {
        Text("\(n)").font(.system(size: 13, weight: .heavy)).foregroundStyle(TripDayDates.halo)
            .frame(width: 26, height: 26)
            .background(Theme.ink, in: .circle)
            .background(TripDayDates.halo.padding(-3).clipShape(.circle))
    }

    private func node(systemImage: String, fill: Color, ink: Color) -> some View {
        Image(systemName: systemImage).font(.system(size: 11, weight: .bold)).foregroundStyle(ink)
            .frame(width: 26, height: 26)
            .background(fill, in: .circle)
            .background(TripDayDates.halo.padding(-3).clipShape(.circle))
    }

    private var emptyCard: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Nothing planned yet").font(.headline).foregroundStyle(Theme.ink)
            Text("A free day, or add places, notes or a list to it.").font(.subheadline).foregroundStyle(Theme.muted)
            HStack(spacing: 8) {
                Menu { addMenu() } label: { Text("Add") }.buttonStyle(.glassProminent)
                Button("Find Nearby", action: findNearby).buttonStyle(.glass)
            }
            .padding(.top, 8)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(18)
        .mistCard()
    }
}

// MARK: - Building the day

/// What one day shows, in order: where the night is spent around the things placed on the day,
/// and between two places a drive.
enum DayRows {
    struct Pill { let text: String; let leaving: Bool }

    enum Kind {
        case stay(Lodging, kicker: String, pill: Pill?)
        case leg(CLLocationCoordinate2D, CLLocationCoordinate2D)
        case stop(Int, Location, Visit?)
        case journey(Transportation)
        case note(Note, NoteTone)
        case list(Checklist)
        case empty
    }

    struct Row: Identifiable {
        let id: String
        let kind: Kind
        /// The plan's entry behind the row, for its actions; a stay drawn around the day has none.
        var item: ItineraryItem? = nil
    }

    static func build(day: ItineraryDay, collection: ComposeApp.Collection) -> [Row] {
        let key = String(describing: day.date)
        let entries = Dictionary(collection.itinerary.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        // Where the night is spent: arriving today, leaving today, or staying on through it.
        let arriving = collection.lodging.first { TripDayDates.dayKey($0.checkIn, tz: $0.timezone) == key }
        let leaving = collection.lodging.first { TripDayDates.dayKey($0.checkOut, tz: $0.timezone) == key }
        let staying = collection.lodging.first { stay in
            guard let a = TripDayDates.dayKey(stay.checkIn, tz: stay.timezone), let b = TripDayDates.dayKey(stay.checkOut, tz: stay.timezone) else { return false }
            return a < key && key < b
        }

        var rows: [Row] = []
        var shownStays = Set<String>()
        var stops = 0
        var notes = 0
        if let leaving, leaving.id != arriving?.id {
            rows.append(Row(id: "out-\(leaving.id)", kind: .stay(leaving, kicker: "CHECK-OUT",
                                                                  pill: TripDayDates.clock(leaving.checkOut, tz: leaving.timezone).map { Pill(text: "by \($0)", leaving: true) })))
            shownStays.insert(leaving.id)
        } else if let staying {
            rows.append(Row(id: "start-\(staying.id)", kind: .stay(staying, kicker: day.items.isEmpty ? "ALL DAY AT" : "START", pill: nil)))
            shownStays.insert(staying.id)
        }

        for item in day.items {
            guard let entry = entries[item.entryId] else { continue }
            switch item.kind {
            case .location, .visit:
                guard let place = collection.locations.first(where: { $0.id == entry.itemId || $0.visits.contains { $0.id == entry.itemId } }) else { continue }
                let visit = place.visits.first { $0.id == entry.itemId }
                    ?? place.visits.first { TripDayDates.dayKey($0.startDate, tz: $0.timezone) == key }
                stops += 1
                rows.append(Row(id: item.entryId, kind: .stop(stops, place, visit), item: item))
            case .transportation:
                guard let journey = collection.transportations.first(where: { $0.id == entry.itemId }) else { continue }
                rows.append(Row(id: item.entryId, kind: .journey(journey), item: item))
            case .lodging:
                guard let stay = collection.lodging.first(where: { $0.id == entry.itemId }), !shownStays.contains(stay.id) else { continue }
                let checkingIn = stay.id == arriving?.id
                let pill = checkingIn ? TripDayDates.clock(stay.checkIn, tz: stay.timezone).map { Pill(text: "from \($0)", leaving: false) } : nil
                rows.append(Row(id: item.entryId, kind: .stay(stay, kicker: checkingIn ? "CHECK-IN" : "STAY", pill: pill), item: item))
                shownStays.insert(stay.id)
            case .note:
                guard let note = collection.notes.first(where: { $0.id == entry.itemId }) else { continue }
                rows.append(Row(id: item.entryId, kind: .note(note, NoteTone.all[notes % NoteTone.all.count]), item: item))
                notes += 1
            case .checklist:
                guard let list = collection.checklists.first(where: { $0.id == entry.itemId }) else { continue }
                rows.append(Row(id: item.entryId, kind: .list(list), item: item))
            default:
                continue
            }
        }

        if let arriving, !shownStays.contains(arriving.id) {
            rows.append(Row(id: "in-\(arriving.id)", kind: .stay(arriving, kicker: "CHECK-IN",
                                                                pill: TripDayDates.clock(arriving.checkIn, tz: arriving.timezone).map { Pill(text: "from \($0)", leaving: false) })))
        } else if let staying, stops > 0 {
            rows.append(Row(id: "back-\(staying.id)", kind: .stay(staying, kicker: "BACK TO", pill: nil)))
        }
        if day.items.isEmpty { rows.append(Row(id: "empty", kind: .empty)) }
        return withDrives(rows)
    }

    /// A drive before each place or stay reached from the last one; a journey covers its own way.
    private static func withDrives(_ rows: [Row]) -> [Row] {
        var out: [Row] = []
        var last: CLLocationCoordinate2D?
        for row in rows {
            switch row.kind {
            case let .stop(_, place, _):
                let here = TripDayDates.coordinate(place.latitude, place.longitude)
                if let last, let here, TripDayDates.apart(last, here) > 300 { out.append(Row(id: "leg-\(row.id)", kind: .leg(last, here))) }
                // Somewhere with no coordinates breaks the chain: a drive from the stop before it would be wrong.
                last = here
            case let .stay(stay, _, _):
                let here = TripDayDates.coordinate(stay.latitude, stay.longitude)
                if let last, let here, TripDayDates.apart(last, here) > 300 { out.append(Row(id: "leg-\(row.id)", kind: .leg(last, here))) }
                last = here
            case let .journey(journey):
                last = TripDayDates.coordinate(journey.destinationLatitude, journey.destinationLongitude)
            default:
                break
            }
            out.append(row)
        }
        return out
    }
}

/// The soft colours notes take in turn down a day, as on the design: sand, sea, mint.
struct NoteTone {
    let fill: Color
    let line: Color

    static let all = [
        NoteTone(fill: Color(light: 0xFBEEDD, dark: 0x2E261C), line: Color(light: 0xEBCFA9, dark: 0x5A4630)),
        NoteTone(fill: Color(light: 0xE2EEFB, dark: 0x1D2635), line: Color(light: 0xBCD0EF, dark: 0x34476A)),
        NoteTone(fill: Color(light: 0xE0F3EA, dark: 0x1A2D25), line: Color(light: 0xB4DDC7, dark: 0x2F5A45)),
    ]
}

// MARK: - Cards

/// A place on the day: its photo, name, category and what it is, then the time of the visit and
/// its note.
private struct StopCard: View {
    let place: Location
    let visit: Visit?
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let large = typeSize.isAccessibilitySize
        let layout = large ? AnyLayout(VStackLayout(alignment: .leading, spacing: 10)) : AnyLayout(HStackLayout(alignment: .top, spacing: 12))
        layout {
            PlacePhoto(place: place, glyph: .title3)
                .frame(width: large ? nil : 64, height: large ? 150 : 64)
                .frame(maxWidth: large ? .infinity : nil)
                .clipShape(.rect(cornerRadius: large ? 18 : 14, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(place.name).font(.headline).foregroundStyle(Theme.ink)
                if let category = place.category {
                    Text("\(category.icon) \(category.displayName)").font(.footnote.weight(.medium)).foregroundStyle(Theme.muted)
                }
                if let description = place.description_, !description.isEmpty {
                    Text(MarkdownText.preview(description)).font(.subheadline).foregroundStyle(Theme.ink.opacity(0.8))
                        .lineLimit(large ? 3 : 2).padding(.top, 3)
                }
                let time = visit.flatMap { TripDayDates.clock($0.startDate, tz: $0.timezone) }
                let note = visit?.notes.flatMap { $0.isEmpty ? nil : $0 }
                if time != nil || note != nil {
                    HStack(alignment: .firstTextBaseline, spacing: 7) {
                        if let time { TimeChip(text: time) }
                        if let note { Text(note).font(.subheadline).foregroundStyle(Theme.ink.opacity(0.8)) }
                    }
                    .padding(.top, 5)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .contentShape(.rect)
    }
}

/// A journey: how and how long, then when it leaves from where and when it gets in where.
private struct JourneyCard: View {
    let journey: Transportation

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(header).font(.caption.weight(.bold)).tracking(0.6).foregroundStyle(Theme.muted)
            Grid(alignment: .leadingFirstTextBaseline, horizontalSpacing: 12, verticalSpacing: 6) {
                end(TripDayDates.clock(journey.date, tz: journey.startTimezone), journey.fromLocation)
                end(TripDayDates.clock(journey.endDate, tz: journey.endTimezone), journey.toLocation)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14).padding(.vertical, 12)
        .mistCard(radius: 18)
        .contentShape(.rect)
    }

    @ViewBuilder
    private func end(_ time: String?, _ place: String?) -> some View {
        if time != nil || (place?.isEmpty == false) {
            GridRow {
                Text(time ?? "").font(.callout.weight(.heavy)).monospacedDigit().foregroundStyle(Theme.ink)
                Text(place ?? "").font(.callout.weight(.semibold)).foregroundStyle(Theme.ink)
            }
        }
    }

    /// "CAR · 4 H 11 MIN · 471 KM", or its name where it says more than the kind.
    private var header: String {
        var parts = [journey.type.uppercased()]
        if let a = journey.date.flatMap(ISODates.parse), let b = journey.endDate.flatMap(ISODates.parse), b > a {
            parts.append(TripDayDates.duration(b.timeIntervalSince(a)).uppercased())
        }
        if let km = journey.distance.flatMap(Double.init), km > 0 {
            parts.append(Measurement(value: km, unit: UnitLength.kilometers).formatted(.measurement(width: .abbreviated, usage: .road)).uppercased())
        }
        return parts.joined(separator: " · ")
    }
}

/// A note read whole on its colour, with its time when it has one.
private struct NoteCard: View {
    let note: Note
    let tone: NoteTone

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                if let time = TripDayDates.clock(note.date, tz: nil) { TimeChip(text: time, plain: true) }
                Text(note.name).font(.callout.weight(.bold)).foregroundStyle(Theme.ink)
            }
            if let content = note.content, !content.isEmpty {
                MarkdownText(markdown: content, font: .subheadline, color: Theme.ink.opacity(0.8))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14).padding(.vertical, 12)
        .background(tone.fill, in: .rect(cornerRadius: 18, style: .continuous))
        .overlay { RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(tone.line, lineWidth: 1) }
        .contentShape(.rect)
    }
}

/// A list on the day: its name and how far along it is.
private struct ListCard: View {
    let list: Checklist

    var body: some View {
        let done = list.items.filter(\.isChecked).count
        VStack(alignment: .leading, spacing: 3) {
            Text(list.name).font(.callout.weight(.bold)).foregroundStyle(Theme.ink)
            Text(list.items.isEmpty ? "Nothing on it yet" : "\(done) of \(list.items.count) done")
                .font(.subheadline).foregroundStyle(Theme.muted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14).padding(.vertical, 12)
        .mistCard(radius: 18)
        .contentShape(.rect)
    }
}

private struct TimeChip: View {
    let text: String
    var plain = false

    var body: some View {
        Text(text).font(.footnote.weight(.bold)).monospacedDigit()
            .padding(.horizontal, 7).padding(.vertical, 1)
            .foregroundStyle(plain ? Theme.ink : Theme.accent)
            .background(plain ? Color(light: 0xFFFFFF, dark: 0x2A3438).opacity(0.75) : Theme.accent.opacity(0.13), in: .rect(cornerRadius: 7))
    }
}

/// The drive from the last place to the next, asked of Maps on the phone: "21 min · 21.2 km".
private struct LegRow: View {
    let from: CLLocationCoordinate2D
    let to: CLLocationCoordinate2D
    @State private var leg: TravelTimes.Leg?

    var body: some View {
        HStack(spacing: 6) {
            Image(systemName: "car.fill").font(.caption)
            if let leg {
                if let time = leg.time { Text(TripDayDates.duration(time)).fontWeight(.bold).foregroundStyle(Theme.ink.opacity(0.85)) }
                Text((leg.time == nil ? "" : "· ") + Measurement(value: leg.meters, unit: UnitLength.meters)
                    .formatted(.measurement(width: .abbreviated, usage: .road)))
            }
        }
        .font(.footnote.weight(.semibold))
        .foregroundStyle(Theme.muted)
        .frame(minHeight: 32, alignment: .leading)
        .task(id: "\(from.latitude),\(from.longitude)>\(to.latitude),\(to.longitude)") {
            leg = await TravelTimes.leg(from, to)
        }
        .accessibilityElement(children: .combine)
    }
}

/// Drives worked out by Maps, kept for the session so going back to a day asks nothing again.
@MainActor
enum TravelTimes {
    struct Leg { let time: TimeInterval?; let meters: Double }
    private static var known: [String: Leg] = [:]

    static func leg(_ a: CLLocationCoordinate2D, _ b: CLLocationCoordinate2D) async -> Leg {
        let key = "\(a.latitude),\(a.longitude)>\(b.latitude),\(b.longitude)"
        if let leg = known[key] { return leg }
        let request = MKDirections.Request()
        request.source = MKMapItem(location: CLLocation(latitude: a.latitude, longitude: a.longitude), address: nil)
        request.destination = MKMapItem(location: CLLocation(latitude: b.latitude, longitude: b.longitude), address: nil)
        request.transportType = .automobile
        let leg: Leg
        if let eta = try? await MKDirections(request: request).calculateETA() {
            leg = Leg(time: eta.expectedTravelTime, meters: eta.distance)
        } else {
            // No route (no network, or across the sea): the distance as the crow flies.
            leg = Leg(time: nil, meters: TripDayDates.apart(a, b))
        }
        known[key] = leg
        return leg
    }
}

// MARK: - Dates and places

enum TripDayDates {
    /// The page behind the timeline, as a ring round each mark so the line seems to pass under it.
    static let halo = Color(light: 0xF1F5F5, dark: 0x0D1619)

    static func date(_ day: ItineraryDay) -> Date {
        var c = DateComponents()
        c.year = Int(day.date.year); c.month = Int(day.date.month.ordinal + 1); c.day = Int(day.date.day)
        return Calendar.current.date(from: c) ?? .now
    }

    /// "2027-01-14" for a date or a date and time, in the time zone it was set in.
    static func dayKey(_ iso: String?, tz: String?) -> String? {
        guard let iso, !iso.isEmpty else { return nil }
        if iso.count <= 10 { return String(iso.prefix(10)) }
        guard let d = ISODates.parse(iso) else { return String(iso.prefix(10)) }
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = tz.flatMap(TimeZone.init(identifier:)) ?? .current
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: d)
    }

    /// "15:00" when the value has a time, in the time zone it was set in; nil for a bare date.
    static func clock(_ iso: String?, tz: String?) -> String? {
        guard let iso, iso.count > 10, let d = ISODates.parse(iso) else { return nil }
        var calendar = Calendar.current
        calendar.timeZone = tz.flatMap(TimeZone.init(identifier:)) ?? .current
        let parts = calendar.dateComponents([.hour, .minute], from: d)
        if parts.hour == 0 && parts.minute == 0 { return nil }
        var style = Date.FormatStyle().hour(.twoDigits(amPM: .abbreviated)).minute(.twoDigits)
        style.timeZone = calendar.timeZone
        return d.formatted(style)
    }

    /// "21 min", "4 h 11 min".
    static func duration(_ seconds: TimeInterval) -> String {
        let minutes = Int((seconds / 60).rounded())
        if minutes < 60 { return "\(max(minutes, 1)) min" }
        let h = minutes / 60, m = minutes % 60
        return m == 0 ? "\(h) h" : "\(h) h \(m) min"
    }

    /// The journey's kind as a symbol: a plane, a train, a boat; a car for the rest.
    static func symbol(_ type: String) -> String {
        switch type.lowercased() {
        case "plane", "flight": "airplane"
        case "train": "tram.fill"
        case "bus": "bus.fill"
        case "boat", "ferry": "ferry.fill"
        case "bike", "bicycle": "bicycle"
        case "walking", "walk": "figure.walk"
        default: "car.fill"
        }
    }

    static func coordinate(_ lat: String?, _ lon: String?) -> CLLocationCoordinate2D? {
        guard let lat = lat.flatMap(Double.init), let lon = lon.flatMap(Double.init), lat != 0 || lon != 0 else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lon)
    }

    static func apart(_ a: CLLocationCoordinate2D, _ b: CLLocationCoordinate2D) -> Double {
        CLLocation(latitude: a.latitude, longitude: a.longitude).distance(from: CLLocation(latitude: b.latitude, longitude: b.longitude))
    }
}
