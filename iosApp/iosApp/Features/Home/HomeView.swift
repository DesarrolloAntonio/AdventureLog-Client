import SwiftUI
import ComposeApp

/// Home, as Android's: a greeting with how many places are visited (or when the next trip
/// starts), the trip on now or next as a ticket, "Your map" with what is left to visit and the
/// countries, regions and cities, what is coming up, and the places updated most recently.
/// Search and the account menu (Calendar, People, Settings) are in the bar.
struct HomeView: View {
    let open: (AppTab) -> Void

    @StateObject private var host = ViewModelHost()
    @State private var state: HomeUiState = HomeUiStateLoading.shared
    @State private var user: UserDetails?
    @State private var showAccount = false
    @State private var showPeople = false
    @State private var showCalendar = false
    @State private var searching = false
    @State private var openTrip: UltraSlimCollection?
    @State private var openPlace: Location?
    @State private var openEvent: CalendarEvent?
    @State private var addingTo: UltraSlimCollection?
    @State private var creatingPlace = false
    @State private var creatingCollection = false

    private var vm: HomeViewModel { host.owner.homeViewModel() }

    var body: some View {
        ScrollView {
            switch onEnum(of: state) {
            case .loading:
                ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 120)
            case .error(let e):
                ContentUnavailableView {
                    Label("Couldn't load home", systemImage: "wifi.exclamationmark")
                } description: {
                    Text(e.message)
                } actions: {
                    Button("Try again") { vm.loadDashboard() }.buttonStyle(.glassProminent)
                }
                .padding(.top, 60)
            case .success(let s):
                content(s.dashboard)
            }
        }
        .refreshable { vm.refreshDashboard() }
        .mistBackground()
        .navigationTitle(greeting)
        .navigationSubtitle(headline)
        .navigationBarTitleDisplayMode(.large)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button { searching = true } label: { Image(systemName: "magnifyingglass") }
                    .accessibilityLabel("Search everything")
                Menu {
                    Button("Calendar", systemImage: "calendar") { showCalendar = true }
                    Button("People", systemImage: "person.2") { showPeople = true }
                    Button("Settings", systemImage: "gearshape") { showAccount = true }
                } label: {
                    Text(initials)
                        .font(.footnote.weight(.bold))
                        .foregroundStyle(Theme.onAccent)
                        .frame(width: 32, height: 32)
                        .background(Theme.accent, in: .circle)
                }
                .accessibilityLabel("Account")
            }
            .sharedBackgroundVisibility(.hidden)
        }
        .navigationDestination(isPresented: $searching) { SearchView() }
        .navigationDestination(isPresented: $showCalendar) { CalendarView() }
        .navigationDestination(isPresented: $showPeople) { PeopleView(me: user?.username) }
        .navigationDestination(isPresented: $showAccount) { SettingsView(onSignOut: { vm.logout() }) }
        .navigationDestination(item: $openTrip) { TripView(collectionId: $0.id, name: $0.name, subtitle: dates($0)) }
        .navigationDestination(item: $openPlace) { PlaceView(placeId: $0.id, name: $0.name, subtitle: whereabouts($0)) }
        .navigationDestination(item: $openEvent) { event in
            if event.type == "visit" {
                PlaceView(placeId: event.resourceId, name: event.title)
            } else {
                TripView(collectionId: event.collectionId ?? "", name: event.tripName, subtitle: event.days)
            }
        }
        .sheet(item: $addingTo) { trip in PlaceFormView(intoCollectionId: trip.id) { vm.refreshDashboard() } }
        .sheet(isPresented: $creatingPlace) { PlaceFormView { vm.refreshDashboard() } }
        .sheet(isPresented: $creatingCollection) { CollectionFormView { vm.refreshDashboard() } }
        .onReceive(NotificationCenter.default.publisher(for: .placeSaved)) { _ in vm.refreshDashboard() }
        // A session can end while the app waits in the background; Home stays alive under the other
        // tabs, so one check here covers the app, as Android's shell does.
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willEnterForegroundNotification)) { _ in
            vm.recheckSession()
        }
        // A trip saved or deleted, or a region ticked, in another tab changes what is here.
        .onAppear { vm.refreshDashboard() }
        .task { for await s in vm.uiState { state = s } }
        .task { for await u in vm.userDetails { user = u } }
    }

    private var dashboard: Dashboard? {
        if case .success(let s) = onEnum(of: state) { return s.dashboard }
        return nil
    }

    /// The trip on now outranks the next one: travelling, that is what Home leads with.
    private func featured(_ d: Dashboard) -> UltraSlimCollection? { d.activeTrip ?? d.upcomingTrips.first }

    /// "Hi John", as Android greets.
    private var greeting: String {
        let name = user?.firstName.trimmingCharacters(in: .whitespaces) ?? ""
        return "Hi \(name.isEmpty ? "there" : name)"
    }

    /// Android's headline, under the greeting: where the next trip stands, or how far the
    /// journal has come. A placeholder of the same height until loaded.
    private var headline: String {
        guard let d = dashboard else { return " " }
        if let trip = featured(d) {
            if d.activeTrip != nil { return "You are in \(trip.name)" }
            switch trip.daysUntilStart?.intValue {
            case nil: return "Your next trip is \(trip.name)"
            case 0?: return "Your next trip starts today"
            case 1?: return "Your next trip starts tomorrow"
            case let days?: return "Your next trip starts in \(days) days"
            }
        }
        let n = Int(d.stats.visitedLocationCount)
        return "\(n == 1 ? "1 place" : "\(n) places") visited so far"
    }

    @ViewBuilder
    private func content(_ d: Dashboard) -> some View {
        let trip = featured(d)
        let comingUp = HomeComingUp.entries(d, featuredId: trip?.id)
        if d.stats.locationCount == 0, d.stats.tripsCount == 0, trip == nil, d.upcomingEvents.isEmpty, d.recentLocations.isEmpty {
            firstRun
        } else {
            VStack(alignment: .leading, spacing: 0) {
                if let trip {
                    FeaturedTrip(trip: trip, isActive: d.activeTrip != nil, open: { openTrip = trip }, add: { addingTo = trip })
                        .padding(.top, 4)
                        .padding(.bottom, 22)
                }

                // Someone shared a collection: often a new account's first reason to open the app.
                if d.inviteCount > 0 {
                    Button {
                        InvitesRequest.pending = true
                        open(.collections)
                    } label: {
                        HStack(spacing: 12) {
                            ToneBadge(systemImage: "envelope.fill", tone: .blue)
                            Text(d.inviteCount == 1
                                 ? "You have an invitation to a collection"
                                 : "You have \(d.inviteCount) invitations to collections")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(Theme.ink)
                                .multilineTextAlignment(.leading)
                            Spacer(minLength: 8)
                            Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
                        }
                        .padding(14)
                        .mistCard()
                    }
                    .buttonStyle(.plain)
                    .padding(.bottom, 22)
                }

                header("Your map", "See world") { open(.world) }
                YourMap(stats: d.stats).padding(.bottom, 22)

                if !comingUp.isEmpty {
                    // The next few in one card, as an agenda; the calendar has the rest.
                    let shown = Array(comingUp.prefix(4))
                    header("Coming up", "See all") { showCalendar = true }
                    VStack(spacing: 0) {
                        ForEach(shown) { entry in
                            let row = ComingUpRow(entry: entry, last: entry.id == shown.last?.id)
                            if entry.opens {
                                Button {
                                    if let t = entry.trip { openTrip = t } else if let e = entry.event { openEvent = e }
                                } label: { row }
                                .buttonStyle(.plain)
                            } else {
                                row
                            }
                        }
                    }
                    .mistCard()
                    .padding(.bottom, 22)
                }

                if !d.recentLocations.isEmpty {
                    header("Recently updated", "See all") { open(.places) }
                    recent(d.recentLocations)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 120)
        }
    }

    /// What a brand new account sees instead of a page of zeros.
    private var firstRun: some View {
        VStack(spacing: 14) {
            Image(systemName: "book.closed").font(.system(size: 44, weight: .semibold)).foregroundStyle(Theme.accent)
            Text("Your journal starts here").font(.title2.weight(.heavy)).foregroundStyle(Theme.ink)
            Text("Add somewhere you have been, or somewhere you are going. Once a trip takes shape, it leads this page.")
                .font(.body).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            Button("Add a place") { creatingPlace = true }.buttonStyle(.glassProminent).tint(Theme.accent)
            Button("Create a collection") { creatingCollection = true }.buttonStyle(.glass)
        }
        .padding(24)
        .frame(maxWidth: .infinity)
        .padding(.top, 60)
    }

    private func header(_ title: String, _ trailing: String, action: @escaping () -> Void) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).font(.title3.weight(.bold)).foregroundStyle(Theme.ink)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            Button(trailing, action: action).font(.subheadline.weight(.semibold))
        }
        .padding(.horizontal, 2)
        .padding(.bottom, 10)
    }

    /// A strip that runs off the screen's edge, like Android's carousel.
    private func recent(_ places: [Location]) -> some View {
        ScrollView(.horizontal) {
            LazyHStack(alignment: .top, spacing: 10) {
                ForEach(places, id: \.id) { place in
                    Button { openPlace = place } label: { RecentCard(place: place) }
                        .buttonStyle(.plain)
                }
            }
            .scrollTargetLayout()
        }
        .scrollIndicators(.hidden)
        .scrollTargetBehavior(.viewAligned)
        .contentMargins(.horizontal, 16, for: .scrollContent)
        .padding(.horizontal, -16)
        .scrollClipDisabled()
    }

    private var initials: String {
        let first = user?.firstName.first.map(String.init) ?? ""
        let last = user?.lastName.first.map(String.init) ?? ""
        let both = (first + last).uppercased()
        return both.isEmpty ? String((user?.username ?? "?").prefix(1)).uppercased() : both
    }
}

/// The trip on now or next, where Android puts it (first, under the greeting), drawn as the iOS
/// screens draw a hero: a teal card with the trip's name, its dates and size, its cover, and a
/// button to add a place to it.
private struct FeaturedTrip: View {
    let trip: UltraSlimCollection
    let isActive: Bool
    let open: () -> Void
    let add: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Button(action: open) {
                HStack(alignment: .top, spacing: 14) {
                    VStack(alignment: .leading, spacing: 4) {
                        Label(isActive ? "On this trip" : "Your next trip", systemImage: "airplane")
                            .font(.caption.weight(.semibold))
                            .textCase(.uppercase)
                            .foregroundStyle(.white.opacity(0.85))
                        Text(trip.name).font(.title2.weight(.bold)).foregroundStyle(.white).lineLimit(2)
                        Text(dates(trip)).font(.subheadline).foregroundStyle(.white.opacity(0.85))
                    }
                    Spacer(minLength: 8)
                    RemoteImage(url: trip.featuredImage) {
                        Rectangle().fill(.white.opacity(0.2))
                            .overlay(Image(systemName: "airplane").font(.title2).foregroundStyle(.white))
                    }
                    .frame(width: 68, height: 68)
                    .clipShape(.rect(cornerRadius: 14, style: .continuous))
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            Button(action: add) {
                Label("Add a place", systemImage: "plus").font(.subheadline.weight(.semibold))
            }
            .buttonStyle(.glass)
            .tint(.white)
            .accessibilityLabel("Add a place to \(trip.name)")
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background { HeroGlow().clipShape(.rect(cornerRadius: Theme.Radius.hero)) }
        .heroCard()
        .accessibilityElement(children: .contain)
    }
}

/// "Your map", as Android's: a ring of the places visited with how many are left in it, then the
/// countries, regions and cities, each out of all of them.
private struct YourMap: View {
    let stats: UserStats

    var body: some View {
        let total = Int(stats.locationCount), done = Int(stats.visitedLocationCount)
        VStack(spacing: 10) {
            HStack(spacing: 18) {
                ZStack {
                    Circle().stroke(Theme.accent.opacity(0.15), lineWidth: 9)
                    Circle()
                        .trim(from: 0, to: total > 0 ? CGFloat(done) / CGFloat(total) : 0)
                        .stroke(Theme.accent, style: StrokeStyle(lineWidth: 9, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                    Text("\(max(total - done, 0))")
                        .font(.system(size: 28, weight: .bold, design: .rounded))
                        .foregroundStyle(Theme.ink)
                        .monospacedDigit()
                        .lineLimit(1)
                        .minimumScaleFactor(0.5)
                        .padding(10)
                }
                .frame(width: 92, height: 92)
                VStack(alignment: .leading, spacing: 2) {
                    Text("still to visit").font(.headline).foregroundStyle(Theme.ink)
                    Text("\(done) of \(total) visited").font(.subheadline).foregroundStyle(Theme.muted)
                }
                Spacer(minLength: 0)
            }
            .padding(18)
            .background(Color(light: 0xC6F1F6, dark: 0x16424A).opacity(0.7), in: .rect(cornerRadius: 26, style: .continuous))
            .accessibilityElement(children: .combine)

            HStack(spacing: 8) {
                figure(Int(stats.visitedCountryCount), Int(stats.totalCountries), "country", "countries", icon: "globe.europe.africa.fill", tone: .teal)
                figure(Int(stats.visitedRegionCount), Int(stats.totalRegions), "region", "regions", icon: "map.fill", tone: .blue)
                figure(Int(stats.visitedCityCount), Int(stats.totalCities), "city", "cities", icon: "building.2.fill", tone: .mint)
            }
        }
    }

    /// One of the three totals, as a frosted tile: its symbol, the number, and out of how many.
    private func figure(_ value: Int, _ total: Int, _ one: String, _ many: String, icon: String, tone: Theme.Tone) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: icon)
                .font(.footnote.weight(.semibold))
                .foregroundStyle(tone.ink)
                .frame(width: 28, height: 28)
                .background(tone.fill, in: .circle)
            Text("\(value)")
                .font(.system(.title2, design: .rounded).weight(.bold))
                .foregroundStyle(Theme.ink)
                .monospacedDigit()
                .minimumScaleFactor(0.6)
                .lineLimit(1)
            VStack(alignment: .leading, spacing: 0) {
                Text(value == 1 ? one : many).font(.subheadline.weight(.medium)).foregroundStyle(Theme.ink)
                Text("of \(total.formatted())").font(.caption).foregroundStyle(Theme.muted)
            }
            .lineLimit(1)
            .minimumScaleFactor(0.8)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .mistCard()
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .accessibilityElement(children: .combine)
    }
}

/// What is coming up, as Android merges it: the other trips ahead and the calendar's events,
/// by date, without the trip already on the ticket or a trip the events list a second time.
struct HomeComingUp: Identifiable {
    let id: String
    let date: String
    let title: String
    let detail: String
    /// The last day, for a trip or a stay already under way.
    var end: String?
    var trip: UltraSlimCollection?
    var event: CalendarEvent?
    var opens: Bool { trip != nil || event?.opens == true }

    static func entries(_ d: Dashboard, featuredId: String?) -> [HomeComingUp] {
        let trips = d.activeTrip != nil ? d.upcomingTrips : Array(d.upcomingTrips.dropFirst())
        let shown = Set(trips.map(\.id) + [featuredId].compactMap { $0 })
        let fromTrips = trips.map { t in
            HomeComingUp(id: "trip-\(t.id)", date: t.startDate ?? "", title: t.name,
                         detail: [DayRange(start: t.startDate, end: t.endDate)?.shortText,
                                  t.adventureCount > 0 ? (t.adventureCount == 1 ? "1 place" : "\(t.adventureCount) places") : nil]
                            .compactMap { $0 }.joined(separator: " · "),
                         end: t.endDate, trip: t)
        }
        let fromEvents = d.upcomingEvents.filter { !($0.type == "collection" && shown.contains($0.collectionId ?? "")) }.map { e in
            HomeComingUp(id: "event-\(e.id)", date: e.start, title: e.title,
                         detail: [e.locationLabel, e.collectionName ?? ""].first { !$0.isEmpty && $0 != e.title } ?? "",
                         end: e.end, event: e)
        }
        return (fromTrips + fromEvents).sorted { $0.date.prefix(10) < $1.date.prefix(10) }
    }

    /// What kind of thing it is, as a symbol, a word and a tone: a trip, a visit, a stay, a journey.
    var kind: (symbol: String, name: String, tone: Theme.Tone) {
        if trip != nil { return ("suitcase.fill", "Trip", .teal) }
        switch event?.type {
        case "collection": return ("suitcase.fill", "Trip", .teal)
        case "visit": return ("mappin.and.ellipse", "Visit", .coral)
        case "lodging": return ("bed.double.fill", "Stay", .blue)
        case "transportation": return ("point.topleft.down.to.point.bottomright.curvepath.fill", "Journey", .amber)
        case "note": return ("note.text", "Note", .mint)
        case "checklist": return ("checklist", "Checklist", .mint)
        default: return ("calendar", "Event", .mint)
        }
    }

    /// "Today", "Tomorrow", "In 3 days", "In 2 weeks", "In 6 months", or "Until 18 Mar" for one
    /// already under way: how far off it is, which a bare "5 JUN" didn't say (next week, or next
    /// year? or begun months ago, as a long journey can be).
    var countdown: String? {
        guard let day = DayRange.day(String(date.prefix(10))) else { return nil }
        let days = Self.daysAway(day)
        switch days {
        case ..<0:
            guard let last = end.flatMap({ DayRange(start: $0, end: $0) }) else { return "On now" }
            return "Until \(last.shortText)"
        case 0: return "Today"
        case 1: return "Tomorrow"
        case 2..<7: return "In \(days) days"
        case 7..<14: return "In a week"
        case 14..<46: return "In \(days / 7) weeks"
        case 46..<350: return "In \(Int((Double(days) / 30.44).rounded())) months"
        case 350..<548: return "In a year"
        default: return "In \(Int((Double(days) / 365.25).rounded())) years"
        }
    }

    /// Today, tomorrow, or under way: what to get ready for.
    var isSoon: Bool {
        DayRange.day(String(date.prefix(10))).map { Self.daysAway($0) <= 1 } ?? false
    }

    /// Whole days from today to [day].
    static func daysAway(_ day: Date) -> Int {
        let cal = Calendar.current
        return cal.dateComponents([.day], from: cal.startOfDay(for: .now), to: cal.startOfDay(for: day)).day ?? 0
    }
}

/// An agenda row: a calendar-page tile with the month and day, then what it is, a line saying
/// where or which trip with its kind's symbol, and how far off it is.
private struct ComingUpRow: View {
    let entry: HomeComingUp
    let last: Bool
    @Environment(\.dynamicTypeSize) private var typeSize
    @ScaledMetric(relativeTo: .title3) private var tile: CGFloat = 48

    var body: some View {
        let date = DayRange.day(String(entry.date.prefix(10)))
        let kind = entry.kind
        let width = min(tile, 62)
        HStack(spacing: 12) {
            DateTile(date: date, tone: kind.tone)
                .frame(width: width)
            VStack(alignment: .leading, spacing: 3) {
                Text(entry.title).font(.body.weight(.semibold)).foregroundStyle(Theme.ink)
                    .lineLimit(typeSize.isAccessibilitySize ? 4 : 2)
                Label {
                    Text(entry.detail.isEmpty ? kind.name : entry.detail).lineLimit(2)
                } icon: {
                    Image(systemName: kind.symbol).foregroundStyle(kind.tone.ink)
                }
                .font(.subheadline)
                .foregroundStyle(Theme.muted)
                .labelStyle(.titleAndIcon)
                if let countdown = entry.countdown {
                    ToneTag(text: countdown, tone: entry.isSoon ? .amber : .teal).padding(.top, 2)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if entry.opens {
                Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
                    .accessibilityHidden(true)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) {
            if !last { Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, width + 24) }
        }
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}

/// A calendar page: the month over the day, and the year under them when it isn't this one.
private struct DateTile: View {
    let date: Date?
    let tone: Theme.Tone

    var body: some View {
        let otherYear = date.map { !Calendar.current.isDate($0, equalTo: .now, toGranularity: .year) } ?? false
        VStack(spacing: 0) {
            Text(date.map { $0.formatted(.dateTime.month(.abbreviated)).uppercased() } ?? "")
                .font(.caption2.weight(.bold))
                .foregroundStyle(tone.ink)
            Text(date.map { $0.formatted(.dateTime.day()) } ?? "–")
                .font(.system(.title2, design: .rounded).weight(.bold))
                .foregroundStyle(Theme.ink)
                .monospacedDigit()
            if otherYear, let date {
                Text(date.formatted(.dateTime.year()))
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(Theme.muted)
            }
        }
        .lineLimit(1)
        .minimumScaleFactor(0.7)
        .padding(.vertical, 6)
        .frame(maxWidth: .infinity)
        .background(tone.fill, in: .rect(cornerRadius: 12, style: .continuous))
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }
}

extension CalendarEvent: @retroactive Identifiable {}

/// A recently visited place as a card: the photo at 4:3, then its name, where it is and when it
/// was last visited, and its rating and category. Every line is drawn, empty or not, so cards
/// side by side keep one height.
private struct RecentCard: View {
    let place: Location
    @Environment(\.colorScheme) private var scheme
    @ScaledMetric(relativeTo: .body) private var width: CGFloat = 176

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            RemoteImage(url: primaryPhoto(place)) {
                Rectangle().fill(Theme.Tone.teal.fill)
                    .overlay(Text(place.category?.icon ?? "📍").font(.largeTitle))
            }
            .aspectRatio(4 / 3, contentMode: .fit)

            VStack(alignment: .leading, spacing: 2) {
                Text(place.name).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink)
                Text(caption.isEmpty ? " " : caption).font(.caption).foregroundStyle(Theme.muted)
                HStack(spacing: 6) {
                    let rating = Int(place.rating?.doubleValue ?? 0)
                    if rating > 0 {
                        Text(String(repeating: "★", count: min(rating, 5))).foregroundStyle(Theme.Tone.amber.ink)
                    }
                    Text(category).foregroundStyle(Theme.muted)
                }
                .font(.caption2)
                .padding(.top, 3)
            }
            .lineLimit(1)
            .padding(.horizontal, 10)
            .padding(.top, 8)
            .padding(.bottom, 10)
        }
        .frame(width: min(width, 260))
        // Clipped first, so the photo takes the corners; the card and its shadow go on outside
        // the clip, which would otherwise cut the shadow off.
        .clipShape(.rect(cornerRadius: 16, style: .continuous))
        .mistCard(radius: 16)
        // A deeper shadow than a plain card's, so the photos lift off the mist. It hangs off a
        // solid shape underneath: on the translucent card itself it would fall under the text too.
        .background {
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(scheme == .dark ? Color(white: 0.12) : .white)
                .shadow(color: Color(light: 0x0A4E66, dark: 0x000000).opacity(scheme == .dark ? 0.5 : 0.18), radius: 12, y: 7)
        }
        .contentShape(.rect(cornerRadius: 16))
        .accessibilityElement(children: .combine)
    }

    private var category: String {
        guard let c = place.category else { return " " }
        return "\(c.icon) \(c.displayName)".trimmingCharacters(in: .whitespaces)
    }

    private var caption: String {
        let latest = place.visits.compactMap { $0.startDate.flatMap(DayRange.day) }.max()
        // The year only when it isn't this one: "9 Nov" for a visit a year ago read as last fortnight.
        let when = latest.map {
            Calendar.current.isDate($0, equalTo: .now, toGranularity: .year)
                ? $0.formatted(.dateTime.day().month(.abbreviated))
                : $0.formatted(.dateTime.day().month(.abbreviated).year())
        }
        return [whereabouts(place), when].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ")
    }
}

extension UltraSlimCollection: @retroactive Identifiable {}
