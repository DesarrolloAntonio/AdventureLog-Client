import SwiftUI
import ComposeApp

/// One collection as a trip, as Android draws it: its dates under the title, where it stands and
/// who sees it, its description, then the views (Items, Itinerary, Map, Stats, Nearby). Items lists
/// what the trip holds by kind, each place with its photo; Itinerary is one day at a time (Claude
/// Design's 2a), with Trip first for what belongs to no one day.
struct TripView: View {
    let collectionId: String
    let name: String
    /// The dates shown under the name from the first frame, before the trip has loaded.
    var subtitle: String = ""

    enum Page: String, Hashable, CaseIterable { case items = "Items", itinerary = "Itinerary", map = "Map", stats = "Stats", nearby = "Nearby" }

    /// What Items shows: everything, or one kind of thing.
    enum Kind: String, CaseIterable { case all = "All", places = "Places", transport = "Transport", lodging = "Lodging", notes = "Notes", checklists = "Checklists" }

    /// A form over the trip: something new in it, or one of its things to edit.
    enum Form: Identifiable {
        case place, transport(String?), lodging(String?), note(String?), checklist(String?), trip
        var id: String {
            switch self {
            case .place: "place"
            case .transport(let id): "transport-\(id ?? "")"
            case .lodging(let id): "lodging-\(id ?? "")"
            case .note(let id): "note-\(id ?? "")"
            case .checklist(let id): "checklist-\(id ?? "")"
            case .trip: "trip"
            }
        }
    }

    @StateObject private var host = ViewModelHost()
    @State private var state = CollectionDetailUiState(collection: nil, isLoading: true, errorMessage: nil)
    @State private var page: Page = .items
    @State private var kind: Kind = .all
    @State private var working = false
    /// The place opened. Not a value link: Home, Search, a place and the calendar push this screen
    /// with a view link or an item, and a value pushed above those finds no destination.
    @State private var openedPlace: Location?
    @State private var message: String?
    @State private var form: Form?
    @State private var userId: String?
    @State private var managing: Location?
    @State private var removing: Location?
    /// A place taken off the trip, until the reloaded trip no longer has it.
    @State private var removedPlaceId: String?
    @State private var collections: [UltraSlimCollection] = []
    @State private var collectionsLoading = false
    @State private var savingCollections = false
    @State private var collectionsError: String?
    /// The heading's height, and whether it has scrolled under the bar, which then shows the name.
    @State private var headingHeight: CGFloat = 80
    @State private var headingHidden = false
    /// The itinerary's day: 0 for Trip, otherwise the day's number. Nil until picked: today on a
    /// trip under way, else the first day.
    @State private var dayPick: Int?

    private var vm: CollectionDetailViewModel { host.owner.collectionDetailViewModel() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                heading
                if let collection = state.collection {
                    // A reload that failed, after a change here or a pull.
                    if let reason = state.errorMessage {
                        StaleNotice(title: "Couldn't refresh this trip", reason: reason) { vm.loadCollection(collectionId: collectionId) }
                            .padding(.bottom, 16)
                    }
                    TripHeader(collection: collection).padding(.bottom, 18)
                    // Five views, as on Android and the web: more than a segmented control holds.
                    ChoiceChips(
                        options: Page.allCases.map { ($0.rawValue, $0.rawValue) },
                        selection: Binding(get: { page.rawValue }, set: { page = Page(rawValue: $0) ?? .items })
                    )
                    .padding(.bottom, 16)

                    switch page {
                    case .items: items(collection)
                    case .itinerary: itinerary(collection)
                    case .map: TripMap(collection: collection)
                    case .stats: TripStats(collection: collection)
                    case .nearby: TripNearby(collection: collection) { vm.loadCollection(collectionId: collectionId) }
                    }
                } else if let error = state.errorMessage {
                    ContentUnavailableView {
                        Label("Couldn't load \(name)", systemImage: "wifi.exclamationmark")
                    } description: {
                        Text(error)
                    } actions: {
                        Button("Try again") { vm.loadCollection(collectionId: collectionId) }.buttonStyle(.glassProminent)
                    }
                    .padding(.top, 60)
                } else {
                    ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 120)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 120)
        }
        .onScrollGeometryChange(for: Bool.self) { geometry in
            geometry.contentOffset.y + geometry.contentInsets.top > headingHeight
        } action: { _, hidden in
            withAnimation(.easeInOut(duration: 0.2)) { headingHidden = hidden }
        }
        .mistBackground()
        // The bar's large title stays on one line and cuts a long name short with an ellipsis,
        // so the name is a heading in the page that wraps, and the bar shows it once the
        // heading has scrolled away.
        .navigationBarTitleDisplayMode(.inline)
        .navigationTitle(headingHidden ? title : "")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button { form = .place } label: { Label("Place", systemImage: "mappin") }
                    Button { form = .transport(nil) } label: { Label("Transport", systemImage: "airplane") }
                    Button { form = .lodging(nil) } label: { Label("Lodging", systemImage: "bed.double") }
                    Button { form = .note(nil) } label: { Label("Note", systemImage: "note.text") }
                    Button { form = .checklist(nil) } label: { Label("Checklist", systemImage: "checklist") }
                } label: {
                    Image(systemName: "plus")
                }
                .accessibilityLabel("Add to trip")
            }
            ToolbarItem(placement: .topBarTrailing) {
                Button { form = .trip } label: { Image(systemName: "pencil") }
                    .accessibilityLabel("Edit trip")
                    .disabled(state.collection == nil)
            }
        }
        .sheet(item: $form) { form in
            let tripName = state.collection?.name ?? name
            let reload = { vm.loadCollection(collectionId: collectionId) }
            switch form {
            case .place: PlaceFormView(intoCollectionId: collectionId, onSaved: reload)
            case .transport(let id):
                TransportFormView(collectionId: collectionId, collectionName: tripName, transportationId: id, onSaved: reload,
                                  onDelete: id.map { id in { vm.deleteTransportation(transportationId: id) } })
            case .lodging(let id):
                LodgingFormView(collectionId: collectionId, collectionName: tripName, lodgingId: id, onSaved: reload,
                                onDelete: id.map { id in { vm.deleteLodging(lodgingId: id) } })
            case .note(let id):
                NoteFormView(collectionId: collectionId, collectionName: tripName, noteId: id, onSaved: reload,
                             onDelete: id.map { id in { vm.deleteNote(noteId: id) } })
            case .checklist(let id):
                ChecklistFormView(collectionId: collectionId, collectionName: tripName, checklistId: id, onSaved: reload,
                                  onDelete: id.map { id in { vm.deleteChecklist(checklistId: id) } })
            case .trip: CollectionFormView(collectionId: collectionId, onSaved: reload)
            }
        }
        .sheet(item: $managing) { place in
            CollectionsPickerView(
                place: place,
                collections: collections,
                loading: collectionsLoading,
                saving: savingCollections,
                error: collectionsError,
                clearError: { collectionsError = nil; vm.clearUpdateCollectionsState() },
                refresh: { vm.refreshCollections() },
                save: { vm.updateAdventureCollections(adventureId: place.id, collectionIds: $0) }
            )
        }
        .confirmationDialog(
            "Remove \(removing?.name ?? "") from this trip?",
            isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } }),
            titleVisibility: .visible,
            presenting: removing
        ) { place in
            Button("Remove from Trip", role: .destructive) {
                removedPlaceId = place.id
                vm.removeFromCollection(location: place, collectionId: collectionId)
            }
        } message: { _ in
            Text("The place stays in Places and in its other collections.")
        }
        .navigationDestination(item: $openedPlace) { PlaceView(placeId: $0.id, name: $0.name, subtitle: whereabouts($0)) }
        .refreshable { vm.loadCollection(collectionId: collectionId) }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { vm.clearActionMessage() } })) {
            Button("OK", role: .cancel) {}
        }
        .task { vm.loadCollection(collectionId: collectionId) }
        .task {
            for await s in vm.uiState {
                state = s
                // Lists elsewhere reload once the server has really taken the place off: told
                // sooner, Places kept the trip in the place's collections and could put it back.
                if let id = removedPlaceId, let trip = s.collection, !trip.locations.contains(where: { $0.id == id }) {
                    removedPlaceId = nil
                    NotificationCenter.default.post(name: .placeSaved, object: nil)
                }
            }
        }
        .task { for await w in vm.itineraryWorking { working = w.boolValue } }
        .task { for await m in vm.actionMessage { message = m } }
        .task { for await user in host.owner.sessionFlow() { userId = user?.uuid } }
        .task { for await c in vm.allCollections { collections = c } }
        .task { for await l in vm.collectionsLoading { collectionsLoading = l.boolValue } }
        .task {
            for await s in vm.updateCollectionsState {
                savingCollections = false
                switch onEnum(of: s) {
                case .loading: savingCollections = true
                case .success:
                    managing = nil
                    vm.clearUpdateCollectionsState()
                    NotificationCenter.default.post(name: .placeSaved, object: nil)
                case .error(let e): collectionsError = e.message
                case .idle: break
                }
            }
        }
        // A delete, or a change to the plan, the server refused.
        .task {
            for await d in vm.deleteState {
                if case .error(let e) = onEnum(of: d) { message = e.message; vm.clearDeleteState() }
            }
        }
    }

    private var title: String { state.collection?.name ?? name }

    /// The trip's name, as large as the bar's large title but wrapping, with its dates under it.
    private var heading: some View {
        let dates = state.collection.map(Self.subtitle) ?? subtitle
        return VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(Theme.title())
                // The bar's large titles are pulled in by the same amount (`iOSApp`).
                .tracking(-0.6)
                .foregroundStyle(Theme.ink)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            if !dates.isEmpty {
                Text(dates).font(.subheadline).foregroundStyle(Theme.muted)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.bottom, 14)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { headingHeight = $0 }
    }

    /// "5–9 Sep · 4 nights · in 8 days"
    private static func subtitle(_ c: ComposeApp.Collection) -> String {
        guard let range = DayRange(start: c.startDate, end: c.endDate) else {
            return c.locations.count == 1 ? "1 place" : "\(c.locations.count) places"
        }
        var parts = [range.shortText]
        if range.nights > 0 { parts.append(range.nights == 1 ? "1 night" : "\(range.nights) nights") }
        if case let .range(start, end) = range {
            let today = Calendar.current.startOfDay(for: .now)
            let days = Calendar.current.dateComponents([.day], from: today, to: start).day ?? 0
            if days > 1 { parts.append("in \(days) days") }
            else if days == 1 { parts.append("tomorrow") }
            else if end >= today { parts.append("on now") }
        }
        return parts.joined(separator: " · ")
    }

    // MARK: Itinerary

    @ViewBuilder
    private func itinerary(_ collection: ComposeApp.Collection) -> some View {
        let plan = IosTrip.shared.plan(collection: collection)
        if plan.days.isEmpty {
            tripWide(collection, plan: plan)
        } else {
            let pick = dayPick ?? firstDay(plan)
            TripDayBar(days: plan.days, selection: Binding(get: { pick }, set: { dayPick = $0 }))
                .padding(.bottom, 18)
            if let day = plan.days.first(where: { Int($0.dayNumber) == pick }) {
                TripDay(
                    day: day,
                    collection: collection,
                    open: { item in
                        if let place = place(for: item, in: collection) { openedPlace = place }
                        else if let edit = edit(for: item, in: collection) { form = edit }
                    },
                    editStay: { form = .lodging($0.id) },
                    findNearby: { page = .nearby },
                    rowMenu: { item in
                        Button("Remove from the Plan", systemImage: "calendar.badge.minus") { vm.removeFromItinerary(entryId: item.entryId) }
                        if let place = place(for: item, in: collection) { placeActions(place) }
                    },
                    addMenu: { addToDay(day, in: collection) }
                )
            } else {
                tripWide(collection, plan: plan)
            }
        }
    }

    /// Today on a trip under way, otherwise the first day.
    private func firstDay(_ plan: CollectionItinerary) -> Int {
        let today = Calendar.current.startOfDay(for: .now)
        let current = plan.days.first { Calendar.current.isDate(TripDayDates.date($0), inSameDayAs: today) }
        return Int((current ?? plan.days.first)?.dayNumber ?? 0)
    }

    /// What can go on a day: what the trip holds that no day has yet, then something new.
    @ViewBuilder
    private func addToDay(_ day: ItineraryDay, in collection: ComposeApp.Collection) -> some View {
        let planned = Set(collection.itinerary.map(\.itemId))
        let date = String(describing: day.date)
        let places = collection.locations.filter { place in !planned.contains(place.id) && !place.visits.contains { planned.contains($0.id) } }
        let journeys = collection.transportations.filter { !planned.contains($0.id) }
        let stays = collection.lodging.filter { !planned.contains($0.id) }
        let notes = collection.notes.filter { !planned.contains($0.id) }
        let lists = collection.checklists.filter { !planned.contains($0.id) }
        Section("On this trip, on no day yet") {
            ForEach(places, id: \.id) { p in Button(p.name, systemImage: "mappin") { vm.addToItinerary(kind: .location, itemId: p.id, date: date) } }
            ForEach(journeys, id: \.id) { j in Button(j.name, systemImage: "car") { vm.addToItinerary(kind: .transportation, itemId: j.id, date: date) } }
            ForEach(stays, id: \.id) { l in Button(l.name, systemImage: "bed.double") { vm.addToItinerary(kind: .lodging, itemId: l.id, date: date) } }
            ForEach(notes, id: \.id) { n in Button(n.name, systemImage: "note.text") { vm.addToItinerary(kind: .note, itemId: n.id, date: date) } }
            ForEach(lists, id: \.id) { c in Button(c.name, systemImage: "checklist") { vm.addToItinerary(kind: .checklist, itemId: c.id, date: date) } }
        }
        Section("New on the trip") {
            Button("Place", systemImage: "mappin") { form = .place }
            Button("Transport", systemImage: "airplane") { form = .transport(nil) }
            Button("Lodging", systemImage: "bed.double") { form = .lodging(nil) }
            Button("Note", systemImage: "note.text") { form = .note(nil) }
            Button("Checklist", systemImage: "checklist") { form = .checklist(nil) }
        }
    }

    /// Trip, ahead of the days: the lists, what is for the whole trip, the ideas, and what the
    /// trip holds that no day has yet.
    @ViewBuilder
    private func tripWide(_ collection: ComposeApp.Collection, plan: CollectionItinerary) -> some View {
        let hero = collection.checklists.first
        if let hero {
            Button { page = .items; kind = .checklists } label: { ChecklistCard(list: hero) }
                .buttonStyle(.plain)
                .accessibilityHint("Opens the lists")
                .padding(.bottom, 20)
        }

        // The list on the teal card isn't drawn a second time as a row.
        let shown: (ItineraryItem) -> Bool = { item in
            item.kind != .checklist || collection.itinerary.first { $0.id == item.entryId }?.itemId != hero?.id
        }
        let context = plan.tripContext.filter(shown)

        if !context.isEmpty {
            SectionLabel(text: "For the whole trip", trailing: "\(context.count)").padding(.bottom, 8)
            itemsCard(context, in: collection).padding(.bottom, 20)
        }

        // Server 0.14's Ideas: on the trip, on no day yet.
        let ideas = plan.ideas.filter(shown)
        if !ideas.isEmpty {
            SectionLabel(text: "Ideas", trailing: "\(ideas.count)").padding(.bottom, 8)
            itemsCard(ideas, in: collection).padding(.bottom, 20)
        }

        // Places, journeys and stays added after the plan was laid out have no day yet; without
        // this they were nowhere on the trip.
        let planned = Set(collection.itinerary.map(\.itemId))
        // Shown before there is a plan too: the server may refuse to build one, and these can be
        // put on it by hand.
        let unplanned: [Unplanned] =
            collection.locations.filter { place in
                !planned.contains(place.id) && !place.visits.contains { planned.contains($0.id) }
            }.map(Unplanned.place)
            + collection.transportations.filter { !planned.contains($0.id) }.map(Unplanned.transport)
            + collection.lodging.filter { !planned.contains($0.id) }.map(Unplanned.stay)
        if !unplanned.isEmpty {
            SectionLabel(text: "Not in the plan", trailing: "\(unplanned.count)").padding(.bottom, 8)
            VStack(spacing: 0) {
                ForEach(Array(unplanned.enumerated()), id: \.element.id) { index, item in
                    let last = index == unplanned.count - 1
                    Group {
                    switch item {
                    case .place(let place):
                        Button { openedPlace = place } label: {
                            TripRow(kind: .location, title: place.name, subtitle: whereabouts(place), showsKind: false,
                                    last: last, chevron: true, place: place)
                        }
                        .buttonStyle(.plain)
                    case .transport(let journey):
                        Button { form = .transport(journey.id) } label: {
                            TripRow(kind: .transportation, title: journey.name, subtitle: route(journey), last: last, chevron: true)
                        }
                        .buttonStyle(.plain)
                    case .stay(let stay):
                        Button { form = .lodging(stay.id) } label: {
                            TripRow(kind: .lodging, title: stay.name,
                                    subtitle: DayRange(start: stay.checkIn, end: stay.checkOut)?.shortText, last: last, chevron: true)
                        }
                        .buttonStyle(.plain)
                    }
                    }
                    .contextMenu {
                        addToPlan(item, days: plan.days, plannedByDays: plan.plannedByDays)
                        if case .place(let place) = item { placeActions(place) }
                    }
                }
            }
            .mistCard()
            .padding(.bottom, 20)
        }

        if plan.isEmpty {
            if plan.canAutoGenerate {
                VStack(alignment: .leading, spacing: 10) {
                    Text("No itinerary yet").font(.headline).foregroundStyle(Theme.ink)
                    Text("Lay the trip out day by day from the dates its places, stays and journeys already have.")
                        .font(.subheadline).foregroundStyle(Theme.muted)
                    Button {
                        vm.autoGenerateItinerary()
                    } label: {
                        ZStack {
                            Text("Build itinerary").opacity(working ? 0 : 1)
                            if working { ProgressView().tint(.white) }
                        }
                        .font(.headline)
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .background { HeroGlow().clipShape(.rect(cornerRadius: 16)) }
                        .heroCard(radius: 16)
                    }
                    .buttonStyle(.plain)
                    .disabled(working)
                }
                .padding(16)
                .mistCard()
                .padding(.bottom, 20)
            }
            // Places, stays and journeys are listed above, under Not in the plan.
            if unplanned.isEmpty && !plan.canAutoGenerate {
                ContentUnavailableView("Nothing here yet", systemImage: "calendar",
                                       description: Text("Add places, stays and journeys to plan this trip."))
            }
        }
    }

    /// "Madrid → Lisbon", or the kind of journey when it has no places.
    private func route(_ journey: Transportation) -> String {
        let ends = [journey.fromLocation, journey.toLocation].compactMap { $0 }.filter { !$0.isEmpty }
        return ends.isEmpty ? journey.type.capitalized : ends.joined(separator: " → ")
    }

    /// Where a place is filed, as Android's place actions: only for its owner, like there.
    @ViewBuilder
    private func placeActions(_ place: Location) -> some View {
        if OwnershipKt.ownedBy(ownerId: place.user.uuid, currentUserId: userId) {
            Section {
                Button("Collections…", systemImage: "rectangle.stack") { managing = place }
                Button("Remove from Trip", systemImage: "folder.badge.minus", role: .destructive) { removing = place }
            }
        }
    }

    /// Puts something that has no day on the plan: for the whole trip, or on one of its days.
    @ViewBuilder
    private func addToPlan(_ item: Unplanned, days: [ItineraryDay], plannedByDays: Bool) -> some View {
        Menu("Add to the Plan", systemImage: "calendar.badge.plus") {
            // Server 0.14 takes only notes and lists for the whole trip; these are places, journeys and stays.
            if !plannedByDays {
                Button("For the Whole Trip") { vm.addToItinerary(kind: item.kind, itemId: item.itemId, date: nil) }
            }
            ForEach(days, id: \.dayNumber) { day in
                Button(dayLabel(day)) { vm.addToItinerary(kind: item.kind, itemId: item.itemId, date: String(describing: day.date)) }
            }
        }
    }

    /// "Saturday 5 Sep · Day 1", or the day's own name where it has one.
    private func dayLabel(_ day: ItineraryDay) -> String {
        var c = DateComponents()
        c.year = Int(day.date.year); c.month = Int(day.date.month.ordinal + 1); c.day = Int(day.date.day)
        let date = Calendar.current.date(from: c).map { $0.formatted(.dateTime.weekday(.wide).day().month(.abbreviated)) } ?? ""
        return day.name.isEmpty ? "\(date) · Day \(day.dayNumber)" : "\(date) · \(day.name)"
    }

    private func itemsCard(_ items: [ItineraryItem], in collection: ComposeApp.Collection) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(items.enumerated()), id: \.element.entryId) { index, item in
                let last = index == items.count - 1
                Group {
                    if let place = place(for: item, in: collection) {
                        Button { openedPlace = place } label: {
                            TripRow(kind: item.kind, title: item.title, subtitle: item.subtitle ?? whereabouts(place), last: last, chevron: true,
                                    place: place)
                        }
                        .buttonStyle(.plain)
                    } else if let edit = edit(for: item, in: collection) {
                        Button { form = edit } label: {
                            TripRow(kind: item.kind, title: item.title, subtitle: item.subtitle, last: last, chevron: true,
                                    markdown: item.kind == .note)
                        }
                        .buttonStyle(.plain)
                    } else {
                        TripRow(kind: item.kind, title: item.title, subtitle: item.subtitle, last: last, chevron: false,
                                markdown: item.kind == .note)
                    }
                }
                // Off the plan only: the place, journey or note itself stays on the trip.
                .contextMenu {
                    Button("Remove from the Plan", systemImage: "calendar.badge.minus") {
                        vm.removeFromItinerary(entryId: item.entryId)
                    }
                    if let place = place(for: item, in: collection) { placeActions(place) }
                }
                .accessibilityAction(named: "Remove from the plan") { vm.removeFromItinerary(entryId: item.entryId) }
            }
        }
        .mistCard()
    }

    /// The place an itinerary entry points at, for the kinds that are places.
    private func place(for item: ItineraryItem, in collection: ComposeApp.Collection) -> Location? {
        guard item.kind == .location || item.kind == .visit,
              let entry = collection.itinerary.first(where: { $0.id == item.entryId }) else { return nil }
        return collection.locations.first { $0.id == entry.itemId || $0.visits.contains { $0.id == entry.itemId } }
    }

    /// The form that edits what an itinerary entry points at, for the kinds that have one.
    private func edit(for item: ItineraryItem, in collection: ComposeApp.Collection) -> Form? {
        guard let id = collection.itinerary.first(where: { $0.id == item.entryId })?.itemId else { return nil }
        switch item.kind {
        case .transportation: return .transport(id)
        case .lodging: return .lodging(id)
        case .note: return .note(id)
        case .checklist: return .checklist(id)
        default: return nil
        }
    }

    // MARK: Items

    /// Android's Items: the kinds as chips with how many of each, then each kind under its heading
    /// with a + to add one. Places are rows with their photos, as in Places.
    @ViewBuilder
    private func items(_ collection: ComposeApp.Collection) -> some View {
        let counts: [Kind: Int] = [
            .places: collection.locations.count, .transport: collection.transportations.count,
            .lodging: collection.lodging.count, .notes: collection.notes.count, .checklists: collection.checklists.count,
        ]
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Kind.allCases, id: \.self) { k in
                    let n = counts[k] ?? 0
                    SheetPill(title: k == .all || n == 0 ? k.rawValue : "\(k.rawValue) \(n)", active: kind == k) { kind = k }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 2)
        }
        .padding(.horizontal, -16)
        .padding(.bottom, 18)

        let shown = Kind.allCases.dropFirst().filter { (kind == .all || kind == $0) && (kind != .all || (counts[$0] ?? 0) > 0) }
        if shown.isEmpty {
            ContentUnavailableView("Nothing here yet", systemImage: "rectangle.stack",
                                   description: Text("Add places, journeys, stays, notes and lists to this trip."))
        }
        ForEach(Array(shown), id: \.self) { k in
            itemsHeading(k, count: counts[k] ?? 0)
            switch k {
            case .places: placesList(collection)
            case .transport: transportList(collection)
            case .lodging: lodgingList(collection)
            case .notes: notes(collection)
            case .checklists: lists(collection)
            case .all: EmptyView()
            }
            Spacer().frame(height: 22)
        }
    }

    private func itemsHeading(_ k: Kind, count: Int) -> some View {
        HStack {
            Text(k.rawValue).font(.title3.weight(.bold)).foregroundStyle(Theme.ink)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            Button {
                switch k {
                case .places: form = .place
                case .transport: form = .transport(nil)
                case .lodging: form = .lodging(nil)
                case .notes: form = .note(nil)
                default: form = .checklist(nil)
                }
            } label: {
                Image(systemName: "plus").font(.body.weight(.semibold)).frame(width: 40, height: 40)
            }
            .foregroundStyle(Theme.ink)
            .accessibilityLabel("Add to \(k.rawValue)")
        }
        .padding(.bottom, 8)
    }

    @ViewBuilder
    private func placesList(_ collection: ComposeApp.Collection) -> some View {
        if collection.locations.isEmpty {
            Text("No places yet").foregroundStyle(Theme.muted).padding(.horizontal, 4)
        } else {
            LazyVStack(spacing: 10) {
                ForEach(collection.locations, id: \.id) { place in
                    PlaceListRow(place: place, open: { openedPlace = place }) {
                        Button("Open", systemImage: "info.circle") { openedPlace = place }
                        placeActions(place)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func transportList(_ collection: ComposeApp.Collection) -> some View {
        if collection.transportations.isEmpty {
            Text("No journeys yet").foregroundStyle(Theme.muted).padding(.horizontal, 4)
        } else {
            VStack(spacing: 0) {
                ForEach(Array(collection.transportations.enumerated()), id: \.element.id) { index, journey in
                    Button { form = .transport(journey.id) } label: {
                        TripRow(kind: .transportation, title: journey.name, subtitle: [route(journey), journey.date.flatMap(DayRange.day)?.formatted(.dateTime.day().month(.abbreviated))].compactMap { $0 }.joined(separator: " · "),
                                showsKind: false, last: index == collection.transportations.count - 1, chevron: true)
                    }
                    .buttonStyle(.plain)
                }
            }
            .mistCard()
        }
    }

    @ViewBuilder
    private func lodgingList(_ collection: ComposeApp.Collection) -> some View {
        if collection.lodging.isEmpty {
            Text("No stays yet").foregroundStyle(Theme.muted).padding(.horizontal, 4)
        } else {
            VStack(spacing: 0) {
                ForEach(Array(collection.lodging.enumerated()), id: \.element.id) { index, stay in
                    Button { form = .lodging(stay.id) } label: {
                        TripRow(kind: .lodging, title: stay.name, subtitle: DayRange(start: stay.checkIn, end: stay.checkOut)?.shortText,
                                showsKind: false, last: index == collection.lodging.count - 1, chevron: true)
                    }
                    .buttonStyle(.plain)
                }
            }
            .mistCard()
        }
    }

    // MARK: Lists

    @ViewBuilder
    private func lists(_ collection: ComposeApp.Collection) -> some View {
        if collection.checklists.isEmpty {
            ContentUnavailableView("No lists yet", systemImage: "checklist",
                                   description: Text("Packing lists and to-dos for this trip show up here."))
        } else {
            VStack(spacing: 14) {
                ForEach(collection.checklists, id: \.id) { list in
                    VStack(alignment: .leading, spacing: 0) {
                        Button { form = .checklist(list.id) } label: {
                            HStack {
                                Text(list.name).font(.headline).foregroundStyle(Theme.ink)
                                Spacer()
                                Text("\(list.items.filter(\.isChecked).count) of \(list.items.count)")
                                    .font(.footnote).foregroundStyle(Theme.faint).monospacedDigit()
                                Image(systemName: "pencil").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 12)
                            .contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Edit \(list.name)")
                        ForEach(list.items, id: \.id) { item in
                            HStack(spacing: 12) {
                                Image(systemName: item.isChecked ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(item.isChecked ? Theme.accent : Theme.glyph)
                                    .font(.title3)
                                Text(item.name)
                                    .foregroundStyle(item.isChecked ? Theme.muted : Theme.ink)
                                    .strikethrough(item.isChecked, color: Theme.muted)
                                Spacer()
                            }
                            .padding(.horizontal, 16)
                            .frame(minHeight: 44)
                            .accessibilityElement(children: .combine)
                            .accessibilityValue(item.isChecked ? "Done" : "Not done")
                        }
                    }
                    .padding(.bottom, 6)
                    .mistCard()
                }
            }
        }
    }

    // MARK: Notes

    @ViewBuilder
    private func notes(_ collection: ComposeApp.Collection) -> some View {
        if collection.notes.isEmpty {
            ContentUnavailableView("No notes yet", systemImage: "note.text",
                                   description: Text("Notes you keep for this trip show up here."))
        } else {
            VStack(spacing: 14) {
                ForEach(collection.notes, id: \.id) { note in
                    Button { form = .note(note.id) } label: {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(alignment: .firstTextBaseline) {
                            Text(note.name).font(.headline).foregroundStyle(Theme.ink)
                            Spacer()
                            if let date = note.date.flatMap(DayRange.day) {
                                Text(date.formatted(.dateTime.day().month(.abbreviated)))
                                    .font(.footnote).foregroundStyle(Theme.faint)
                            }
                        }
                        if let content = note.content, !content.isEmpty {
                            MarkdownText(markdown: content, color: Theme.muted)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
                    .mistCard()
                    .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }
}

/// The packing list in teal: how much is packed and how much is left.
private struct ChecklistCard: View {
    let list: Checklist

    var body: some View {
        let done = list.items.filter(\.isChecked).count
        let left = list.items.count - done
        HStack(spacing: 12) {
            Image(systemName: "checklist")
                .font(.system(size: 18, weight: .semibold))
                .frame(width: 38, height: 38)
                .background(.white.opacity(0.2), in: .circle)
            VStack(alignment: .leading, spacing: 1) {
                Text(list.name).font(.body.weight(.bold))
                Text(list.items.isEmpty ? "Nothing on it yet" : "\(done) of \(list.items.count) done · \(left) to go")
                    .font(.footnote)
                    .foregroundStyle(.white.opacity(0.9))
            }
            Spacer()
        }
        .padding(.horizontal, 14)
        .frame(minHeight: 62)
        .background { HeroGlow().clipShape(.rect(cornerRadius: Theme.Radius.card)) }
        .heroCard(radius: Theme.Radius.card)
        .accessibilityElement(children: .combine)
    }
}

/// Something on the trip that the itinerary has no day for.
private enum Unplanned: Identifiable {
    case place(Location), transport(Transportation), stay(Lodging)

    var id: String {
        switch self {
        case .place(let p): "place-\(p.id)"
        case .transport(let t): "transport-\(t.id)"
        case .stay(let l): "stay-\(l.id)"
        }
    }
    var itemId: String {
        switch self {
        case .place(let p): p.id
        case .transport(let t): t.id
        case .stay(let l): l.id
        }
    }

    var kind: ItineraryItemKind {
        switch self {
        case .place: .location
        case .transport: .transportation
        case .stay: .lodging
        }
    }
}

/// A row of a day: a dot coloured by kind, its title and detail.
private struct TripRow: View {
    let kind: ItineraryItemKind
    let title: String
    let subtitle: String?
    var showsKind = true
    let last: Bool
    let chevron: Bool
    /// A place's row shows its photo where the others have a dot.
    var place: Location? = nil
    /// Whether [subtitle] is Markdown (a note's content), drawn as a one-line preview rather than
    /// with its asterisks and brackets.
    var markdown = false

    var body: some View {
        HStack(spacing: 12) {
            if let place {
                PlacePhoto(place: place, glyph: .body)
                    .frame(width: 40, height: 40)
                    .clipShape(.rect(cornerRadius: 10, style: .continuous))
                    .accessibilityHidden(true)
            } else {
                Circle().fill(dot).frame(width: 9, height: 9).accessibilityHidden(true)
            }
            HStack {
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).foregroundStyle(Theme.ink)
                    Text(detail)
                        .font(.footnote).foregroundStyle(Theme.muted).lineLimit(2)
                }
                Spacer(minLength: 8)
                if chevron {
                    Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
                }
            }
            .padding(.vertical, 10)
            .frame(minHeight: place == nil ? 58 : 62)
            .overlay(alignment: .bottom) {
                if !last { Rectangle().fill(Theme.separator).frame(height: 0.5) }
            }
        }
        .padding(.horizontal, 16)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }

    private var detail: AttributedString {
        let kind = showsKind ? kindName : nil
        guard let subtitle, !subtitle.isEmpty else { return AttributedString(kind ?? "") }
        let text = markdown ? MarkdownText.preview(subtitle) : AttributedString(subtitle)
        return kind.map { AttributedString("\($0) · ") + text } ?? text
    }

    private var dot: Color {
        switch kind {
        case .transportation: Theme.Tone.blue.ink
        case .lodging: Theme.Tone.coral.ink
        case .note: Theme.Tone.amber.ink
        case .checklist: Theme.Tone.mint.ink
        default: Theme.accent
        }
    }

    private var kindName: String {
        switch kind {
        case .transportation: "Transport"
        case .lodging: "Lodging"
        case .note: "Note"
        case .checklist: "List"
        default: "Place"
        }
    }
}

/// The top of a trip, as Android's: where it stands and who sees it, then its description.
private struct TripHeader: View {
    let collection: ComposeApp.Collection

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                // A folder (no dates) has no status tag, as on the Collections list: "Folder" told nothing.
                if let status {
                    ToneTag(text: status.text, tone: status.tone, systemImage: status.image)
                }
                ToneTag(text: collection.isPublic ? "Public" : "Private", tone: .teal,
                        systemImage: collection.isPublic ? "globe" : "lock.fill")
            }
            if !collection.description_.isEmpty {
                let long = collection.description_.count > 70 || collection.description_.contains("\n")
                if expanded || !long {
                    MarkdownText(markdown: collection.description_)
                } else {
                    // One line with More: the description pushed the itinerary off the screen.
                    Button { withAnimation(.snappy) { expanded = true } } label: {
                        HStack(alignment: .firstTextBaseline, spacing: 6) {
                            Text(MarkdownText.preview(collection.description_)).foregroundStyle(Theme.muted).lineLimit(1)
                            Text("More").fontWeight(.semibold).foregroundStyle(Theme.accent)
                        }
                        .font(.subheadline)
                    }
                    .buttonStyle(.plain)
                    .accessibilityHint("Shows the whole description")
                }
            }
        }
    }

    @State private var expanded = false

    /// Where the trip stands: Upcoming, In progress, Completed; nothing for a folder.
    private var status: (text: String, tone: Theme.Tone, image: String?)? {
        guard let range = DayRange(start: collection.startDate, end: collection.endDate), case let .range(start, end) = range else {
            return nil
        }
        let today = Calendar.current.startOfDay(for: .now)
        if today < start { return ("Upcoming", .blue, "airplane") }
        if today > end { return ("Completed", .green, "checkmark") }
        return ("In progress", .amber, "location.fill")
    }
}
