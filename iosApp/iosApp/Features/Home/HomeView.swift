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
                TripView(collectionId: event.collectionId ?? event.resourceId, name: event.title)
            }
        }
        .sheet(item: $addingTo) { trip in PlaceFormView(intoCollectionId: trip.id) { vm.refreshDashboard() } }
        .sheet(isPresented: $creatingPlace) { PlaceFormView { vm.refreshDashboard() } }
        .sheet(isPresented: $creatingCollection) { CollectionFormView { vm.refreshDashboard() } }
        .onReceive(NotificationCenter.default.publisher(for: .placeSaved)) { _ in vm.refreshDashboard() }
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
                    header("Coming up", "See all") { showCalendar = true }
                    VStack(spacing: 8) {
                        ForEach(comingUp) { entry in
                            Button {
                                if let t = entry.trip { openTrip = t } else if let e = entry.event { openEvent = e }
                            } label: { ComingUpRow(entry: entry) }
                            .buttonStyle(.plain)
                        }
                    }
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
            Text(title).font(.title3.weight(.heavy)).foregroundStyle(Theme.ink)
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

/// The trip on now or next as a ticket, as Android's: its cover on the left, the name and its
/// description, the FROM / TO / PLACES stubs, and + to add a place to it.
private struct FeaturedTrip: View {
    let trip: UltraSlimCollection
    let isActive: Bool
    let open: () -> Void
    let add: () -> Void

    var body: some View {
        Button(action: open) {
            HStack(spacing: 0) {
                RemoteImage(url: trip.featuredImage) {
                    Rectangle().fill(Theme.Tone.teal.fill)
                        .overlay(Image(systemName: "airplane").font(.title).foregroundStyle(Theme.Tone.teal.ink))
                }
                .frame(width: 110)
                .frame(maxHeight: .infinity)
                VStack(alignment: .leading, spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(isActive ? "ON THIS TRIP" : "NEXT TRIP").font(.caption2.weight(.bold)).tracking(0.9).foregroundStyle(Theme.accent)
                        Text(trip.name).font(.title3.weight(.heavy)).foregroundStyle(Theme.ink).lineLimit(2)
                        let line = trip.description_.split(separator: "\n").first.map(String.init) ?? ""
                        if !line.isEmpty { Text(line).font(.footnote).foregroundStyle(Theme.muted).lineLimit(2) }
                    }
                    .padding(.trailing, 44)
                    HStack(alignment: .top, spacing: 16) {
                        if let from = Self.day(trip.startDate) { stub("From", from) }
                        if let to = Self.day(trip.endDate), trip.endDate != trip.startDate { stub("To", to) }
                        stub("Places", "\(trip.adventureCount)")
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
            }
            .frame(minHeight: 132)
            .fixedSize(horizontal: false, vertical: true)
            .clipShape(.rect(cornerRadius: Theme.Radius.card, style: .continuous))
            .mistCard()
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .overlay(alignment: .topTrailing) {
            Button(action: add) {
                Image(systemName: "plus").font(.body.weight(.bold)).frame(width: 40, height: 40)
                    .background(Theme.Tone.teal.fill, in: .circle)
            }
            .buttonStyle(.plain)
            .foregroundStyle(Theme.accent)
            .padding(10)
            .accessibilityLabel("Add a place to \(trip.name)")
        }
        .accessibilityElement(children: .contain)
    }

    private func stub(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label.uppercased()).font(.caption2.weight(.bold)).tracking(0.8).foregroundStyle(Theme.muted)
            Text(value).font(.headline.weight(.heavy)).foregroundStyle(Theme.ink).lineLimit(1).minimumScaleFactor(0.8)
        }
    }

    /// "5 SEP", as a ticket prints a date.
    static func day(_ iso: String?) -> String? {
        iso.flatMap(DayRange.day)?.formatted(.dateTime.day().month(.abbreviated)).uppercased()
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
                        .font(.system(size: 30, weight: .heavy, design: .rounded))
                        .foregroundStyle(Theme.ink)
                        .monospacedDigit()
                        .minimumScaleFactor(0.6)
                        .padding(10)
                }
                .frame(width: 92, height: 92)
                VStack(alignment: .leading, spacing: 2) {
                    Text("still to visit").font(.title3.weight(.heavy)).foregroundStyle(Theme.ink)
                    Text("\(done) of \(total) visited").font(.subheadline).foregroundStyle(Theme.muted)
                }
                Spacer(minLength: 0)
            }
            .padding(18)
            .background(Color(light: 0xC6F1F6, dark: 0x16424A).opacity(0.7), in: .rect(cornerRadius: 26, style: .continuous))
            .accessibilityElement(children: .combine)

            HStack(spacing: 8) {
                figure(Int(stats.visitedCountryCount), Int(stats.totalCountries), "country", "countries", lobes: 9, tone: nil)
                figure(Int(stats.visitedRegionCount), Int(stats.totalRegions), "region", "regions", lobes: 4, tone: .blue)
                figure(Int(stats.visitedCityCount), Int(stats.totalCities), "city", "cities", lobes: 12, tone: .mint)
            }
        }
    }

    private func figure(_ value: Int, _ total: Int, _ one: String, _ many: String, lobes: Int, tone: Theme.Tone?) -> some View {
        VStack(spacing: 6) {
            Text("\(value)")
                .font(.system(size: 26, weight: .heavy, design: .rounded))
                .foregroundStyle(tone?.ink ?? Theme.onAccent)
                .monospacedDigit()
                .minimumScaleFactor(0.6)
                .frame(width: 76, height: 76)
                .background(tone?.fill ?? Theme.accent, in: StampShape(lobes: lobes, depth: 0.08))
            Text(value == 1 ? one : many).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink)
            Text("of \(total.formatted())").font(.caption).foregroundStyle(Theme.muted)
        }
        .frame(maxWidth: .infinity)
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
    var trip: UltraSlimCollection?
    var event: CalendarEvent?

    static func entries(_ d: Dashboard, featuredId: String?) -> [HomeComingUp] {
        let trips = d.activeTrip != nil ? d.upcomingTrips : Array(d.upcomingTrips.dropFirst())
        let shown = Set(trips.map(\.id) + [featuredId].compactMap { $0 })
        let fromTrips = trips.map { t in
            HomeComingUp(id: "trip-\(t.id)", date: t.startDate ?? "", title: t.name,
                         detail: [DayRange(start: t.startDate, end: t.endDate)?.shortText,
                                  t.adventureCount > 0 ? (t.adventureCount == 1 ? "1 place" : "\(t.adventureCount) places") : nil]
                            .compactMap { $0 }.joined(separator: " · "),
                         trip: t)
        }
        let fromEvents = d.upcomingEvents.filter { !($0.type == "collection" && shown.contains($0.collectionId ?? "")) }.map { e in
            HomeComingUp(id: "event-\(e.id)", date: e.start, title: e.title,
                         detail: [e.locationLabel, e.collectionName ?? ""].first { !$0.isEmpty && $0 != e.title } ?? "",
                         event: e)
        }
        return (fromTrips + fromEvents).sorted { $0.date.prefix(10) < $1.date.prefix(10) }
    }
}

/// A dated row: the day and month in a narrow column, then what happens on it.
private struct ComingUpRow: View {
    let entry: HomeComingUp

    var body: some View {
        let date = DayRange.day(String(entry.date.prefix(10)))
        HStack(spacing: 12) {
            VStack(spacing: 0) {
                Text(date.map { $0.formatted(.dateTime.day()) } ?? "–").font(.body.weight(.bold)).foregroundStyle(Theme.ink)
                Text(date.map { $0.formatted(.dateTime.month(.abbreviated)).uppercased() } ?? "").font(.caption2.weight(.semibold)).foregroundStyle(Theme.muted)
            }
            .frame(width: 40)
            VStack(alignment: .leading, spacing: 1) {
                Text(entry.title).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink).lineLimit(1)
                if !entry.detail.isEmpty { Text(entry.detail).font(.footnote).foregroundStyle(Theme.muted).lineLimit(1) }
            }
            Spacer(minLength: 8)
            Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
        }
        .padding(.horizontal, 14)
        .frame(minHeight: 56)
        .mistCard(radius: 16)
        .accessibilityElement(children: .combine)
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
