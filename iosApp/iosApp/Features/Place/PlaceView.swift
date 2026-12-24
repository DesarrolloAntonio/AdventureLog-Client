import SwiftUI
import MapKit
import ComposeApp

/// One place, as the Mist-Place artboard draws it: its name as the title and where it is under
/// it, tags for its stars, category and visit state, its photos in a card you swipe, Directions
/// in teal beside Add visit, the details (last visit, collection, coordinates), each visit (tap one
/// to change or delete it), its trails, and what it's about.
struct PlaceView: View {
    let placeId: String
    /// Shown as the title while the place loads.
    let name: String
    /// Where it is, shown under the title from the first frame. A subtitle that appears only once
    /// the place has loaded grows the large title after the scroll view has laid out, and the
    /// title stays folded into the bar.
    var subtitle: String = ""

    @StateObject private var host = ViewModelHost()
    @State private var state: LocationState = LocationState.Loading.shared
    @State private var collections: [UltraSlimCollection] = []
    @State private var message: String?
    @State private var stale: String?
    @State private var editing = false
    @State private var addingVisit = false
    /// The visit being changed, by id.
    @State private var editingVisit: String?
    /// The attachment being downloaded to open, which shows a spinner on its row.
    @State private var openingAttachment: String?
    @Environment(\.openURL) private var openURL
    @Environment(\.dynamicTypeSize) private var typeSize

    private var vm: AdventureDetailViewModel { host.owner.adventureDetailViewModel() }

    var body: some View {
        // One scroll view from the first frame: the large title only stays large when the screen
        // starts with the scroll view under it, not a spinner swapped for one.
        ScrollView {
            switch onEnum(of: state) {
            case .loading:
                ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 120)
            case .error(let e):
                ContentUnavailableView {
                    Label("Couldn't load \(name)", systemImage: "wifi.exclamationmark")
                } description: {
                    Text(e.message)
                } actions: {
                    Button("Try again") { vm.loadLocation(locationId: placeId) }.buttonStyle(.glassProminent)
                }
                .padding(.top, 60)
            case .success(let s):
                content(s.location)
            }
        }
        .navigationTitle(loaded?.name ?? name)
        .navigationSubtitle(loaded.map(whereabouts) ?? subtitle)
        .toolbar { if let place = loaded { toolbar(place) } }
        .refreshable { vm.loadLocation(locationId: placeId) }
        .mistBackground()
        .navigationBarTitleDisplayMode(.large)
        .opensLargeTitle()
        .task { vm.loadLocation(locationId: placeId) }
        .task { for await s in vm.locationState { state = s } }
        .task { for await c in vm.collections { collections = c } }
        .task { for await m in vm.attachmentMessage { message = m } }
        .task { for await m in vm.staleMessage { stale = m } }
        .task { for await id in vm.openingAttachmentId { openingAttachment = id } }
        .sheet(isPresented: $editing) {
            PlaceFormView(placeId: placeId) { vm.loadLocation(locationId: placeId) }
        }
        .sheet(isPresented: $addingVisit) {
            VisitFormView(placeId: placeId, placeName: loaded?.name ?? name) { vm.loadLocation(locationId: placeId) }
        }
        .sheet(item: Binding(get: { editingVisit.map(EditedVisit.init) }, set: { editingVisit = $0?.id })) { visit in
            VisitFormView(placeId: placeId, placeName: loaded?.name ?? name, visitId: visit.id) { vm.loadLocation(locationId: placeId) }
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { vm.clearAttachmentMessage() } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private var loaded: Location? {
        if case .success(let s) = onEnum(of: state) { return s.location }
        return nil
    }

    private func content(_ place: Location) -> some View {
            VStack(alignment: .leading, spacing: 0) {
                if let stale {
                    StaleNotice(title: "Couldn't refresh this place", reason: stale) { vm.loadLocation(locationId: placeId) }
                        .padding(.bottom, 14)
                }
                tags(place)

                if !place.images.isEmpty {
                    PhotoCarousel(urls: place.images.map(\.image))
                        .padding(.top, 14)
                }

                actions(place).padding(.top, 16)

                details(place)

                visits(place)

                trails(place)

                attachments(place)

                if let about = place.description_, !about.isEmpty {
                    SectionLabel(text: "About").padding(.top, 22).padding(.bottom, 8)
                    MarkdownText(markdown: about)
                        .padding(16)
                        .mistCard()
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 2)
            .padding(.bottom, 120)
    }

    @ToolbarContentBuilder
    private func toolbar(_ place: Location) -> some ToolbarContent {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button { vm.shareLocation(location: place) } label: { Image(systemName: "square.and.arrow.up") }
                    .accessibilityLabel("Share")
                Menu {
                    Button { editing = true } label: { Label("Edit", systemImage: "pencil") }
                    Button { addingVisit = true } label: { Label("Add visit", systemImage: "plus") }
                    // The server's link: a web page only, never another app's scheme.
                    if let link = place.link.flatMap({ WebLinksKt.isWebLink(url: $0) ? URL(string: $0.trimmingCharacters(in: .whitespaces)) : nil }) {
                        Button("Open website", systemImage: "safari") { openURL(link) }
                    }
                } label: {
                    Image(systemName: "ellipsis")
                }
                .accessibilityLabel("More")
            }
    }

    // MARK: Tags

    private func tags(_ place: Location) -> some View {
        FlowTags {
            if let rating = place.rating?.doubleValue, rating > 0 {
                ToneTag(text: rating.formatted(.number.precision(.fractionLength(0...1))), tone: .amber, systemImage: "star.fill")
            }
            if let category = place.category {
                ToneTag(text: category.displayName, tone: categoryTone(category.name))
            }
            visitTag(place)
            // Without the machine tags another app leaves ("tb:<uuid>"), as Android shows them.
            ForEach(TagsKt.userTags(place.tags), id: \.self) { tag in
                ToneTag(text: tag, tone: .mint, systemImage: "tag")
            }
        }
    }

    // MARK: Actions

    /// Directions in teal beside Add visit; at the accessibility sizes each takes a row.
    private func actions(_ place: Location) -> some View {
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(spacing: 10))
            : AnyLayout(HStackLayout(spacing: 10))
        return layout {
            if let coordinate = coordinate(place) {
                Button { directions(to: coordinate, name: place.name) } label: {
                    Label("Directions", systemImage: "location.fill")
                        .font(.headline)
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .background { HeroGlow().clipShape(.rect(cornerRadius: 18)) }
                        .heroCard(radius: 18)
                }
                .buttonStyle(.plain)
            }
            Button { addingVisit = true } label: {
                HStack(spacing: 10) {
                    ToneBadge(systemImage: "plus", tone: .coral, size: 28)
                    Text("Add visit").font(.headline).foregroundStyle(Theme.ink)
                }
                .frame(maxWidth: .infinity, minHeight: 52)
                .mistCard(radius: 18)
            }
            .buttonStyle(.plain)
        }
    }

    private func directions(to coordinate: CLLocationCoordinate2D, name: String) {
        let item = MKMapItem(location: CLLocation(latitude: coordinate.latitude, longitude: coordinate.longitude), address: nil)
        item.name = name
        item.openInMaps(launchOptions: [MKLaunchOptionsDirectionsModeKey: MKLaunchOptionsDirectionsModeDefault])
    }

    // MARK: Details

    @ViewBuilder
    private func details(_ place: Location) -> some View {
        let lastVisit = place.visits.compactMap { $0.startDate.flatMap(DayRange.day) }.max()
        let coordinate = coordinate(place)
        let price = place.price.map { $0.doubleValue.formatted(.currency(code: place.priceCurrency ?? "USD")) }
        if lastVisit != nil || price != nil || !collections.isEmpty || coordinate != nil {
            SectionLabel(text: "Details").padding(.top, 22).padding(.bottom, 8)
            VStack(spacing: 0) {
                if let lastVisit {
                    DetailRow(systemImage: "calendar", tone: .amber, title: "Last visit") {
                        Text(lastVisit.formatted(.dateTime.day().month(.abbreviated).year()))
                    }
                }
                if let price {
                    if lastVisit != nil { RowSeparator() }
                    DetailRow(systemImage: "creditcard", tone: .coral, title: "Price") { Text(price) }
                }
                if !collections.isEmpty {
                    if lastVisit != nil || price != nil { RowSeparator() }
                    NavigationLink {
                        if collections.count == 1 { TripView(collectionId: collections[0].id, name: collections[0].name, subtitle: dates(collections[0])) } else { PlaceCollections(placeName: loaded?.name ?? name, collections: collections) }
                    } label: {
                        DetailRow(systemImage: "rectangle.stack", tone: .mint, title: collections.count == 1 ? "Collection" : "Collections") {
                            HStack(spacing: 6) {
                                Text(collections.count == 1 ? collections[0].name : "\(collections.count)")
                                Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.glyph)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
                if let coordinate {
                    if lastVisit != nil || price != nil || !collections.isEmpty { RowSeparator() }
                    DetailRow(systemImage: "mappin", tone: .blue, title: "Coordinates") {
                        Text(Self.format(coordinate)).monospacedDigit()
                    }
                    .textSelection(.enabled)
                }
            }
            .mistCard()
        }
    }

    // MARK: Visits and trails

    /// Each visit, newest first: its days and its note. Tapping one opens it to change or delete.
    @ViewBuilder
    private func visits(_ place: Location) -> some View {
        let visits = place.visits.sorted { ($0.startDate ?? "") > ($1.startDate ?? "") }
        if !visits.isEmpty {
            SectionLabel(text: "Visits", trailing: "\(visits.count)").padding(.top, 22).padding(.bottom, 8)
            VStack(spacing: 0) {
                ForEach(Array(visits.enumerated()), id: \.element.id) { index, visit in
                    if index > 0 { RowSeparator() }
                    // A timed visit is stored in UTC: its days and hours show in its own zone, as on the web.
                    let allDay = VisitTimesKt.isAllDayVisit(startDate: visit.startDate, endDate: visit.endDate)
                    let start = allDay ? visit.startDate : VisitTimesKt.visitLocalDateTime(stored: visit.startDate, zone: visit.timezone)
                    let end = allDay ? visit.endDate : VisitTimesKt.visitLocalDateTime(stored: visit.endDate, zone: visit.timezone)
                    Button { editingVisit = visit.id } label: {
                        HStack(spacing: 12) {
                            ToneBadge(systemImage: "calendar", tone: .amber)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(DayRange(start: start, end: end)?.shortText ?? "No date")
                                    .foregroundStyle(Theme.ink)
                                if !allDay, let from = VisitTimesKt.timeOfDay(isoDateTime: start) {
                                    let until = VisitTimesKt.timeOfDay(isoDateTime: end).map { "–\($0)" } ?? ""
                                    let zone = visit.timezone.map { " · \($0.replacingOccurrences(of: "_", with: " "))" } ?? ""
                                    Text(from + until + zone).font(.footnote).foregroundStyle(Theme.muted).monospacedDigit()
                                }
                                if let notes = visit.notes, !notes.isEmpty {
                                    Text(notes).font(.footnote).foregroundStyle(Theme.muted).lineLimit(2)
                                }
                            }
                            Spacer(minLength: 8)
                            Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.glyph)
                        }
                        .padding(.horizontal, 14).padding(.vertical, 10)
                        .frame(minHeight: 52)
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .accessibilityHint("Opens the visit to change or delete it")
                }
            }
            .mistCard()
        }
    }

    /// The trails linked to the place; each opens its page (AllTrails, Wanderer...) in the browser.
    @ViewBuilder
    private func trails(_ place: Location) -> some View {
        if !place.trails.isEmpty {
            SectionLabel(text: "Trails", trailing: "\(place.trails.count)").padding(.top, 22).padding(.bottom, 8)
            VStack(spacing: 0) {
                ForEach(Array(place.trails.enumerated()), id: \.element.id) { index, trail in
                    if index > 0 { RowSeparator() }
                    let url = [trail.link, trail.wandererLink].compactMap { $0 }.first { WebLinksKt.isWebLink(url: $0) }
                        .flatMap { URL(string: $0.trimmingCharacters(in: .whitespaces)) }
                    Button { if let url { openURL(url) } } label: {
                        HStack(spacing: 12) {
                            ToneBadge(systemImage: "figure.hiking", tone: .mint)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(trail.name).foregroundStyle(Theme.ink)
                                if let host = url?.host() {
                                    Text(host).font(.footnote).foregroundStyle(Theme.muted)
                                }
                            }
                            Spacer(minLength: 8)
                            if url != nil {
                                Image(systemName: "arrow.up.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.glyph)
                            }
                        }
                        .padding(.horizontal, 14).padding(.vertical, 10)
                        .frame(minHeight: 52)
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .disabled(url == nil)
                }
            }
            .mistCard()
        }
    }

    /// Files kept with the place (tickets, PDFs, GPX), as Android lists them: each is downloaded
    /// with the signed-in session and handed to whatever on the phone opens it.
    @ViewBuilder
    private func attachments(_ place: Location) -> some View {
        if !place.attachments.isEmpty {
            SectionLabel(text: "Attachments", trailing: "\(place.attachments.count)").padding(.top, 22).padding(.bottom, 8)
            VStack(spacing: 0) {
                ForEach(Array(place.attachments.enumerated()), id: \.element.id) { index, file in
                    if index > 0 { RowSeparator() }
                    Button { vm.openAttachment(attachment: file) } label: {
                        HStack(spacing: 12) {
                            ToneBadge(systemImage: Self.icon(for: file.`extension`), tone: .amber)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(Self.title(file)).foregroundStyle(Theme.ink).lineLimit(2)
                                if !file.`extension`.isEmpty {
                                    Text(file.`extension`.trimmingCharacters(in: CharacterSet(charactersIn: ".")).uppercased())
                                        .font(.footnote).foregroundStyle(Theme.muted)
                                }
                            }
                            Spacer(minLength: 8)
                            if openingAttachment == file.id {
                                ProgressView()
                            } else {
                                Image(systemName: "arrow.down.circle").font(.body).foregroundStyle(Theme.glyph)
                            }
                        }
                        .padding(.horizontal, 14).padding(.vertical, 10)
                        .frame(minHeight: 52)
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .disabled(openingAttachment != nil)
                    .accessibilityHint("Downloads and opens the file")
                }
            }
            .mistCard()
        }
    }

    /// Its name, or the file's own name without the folder and the query.
    private static func title(_ file: Attachment) -> String {
        if let name = file.name, !name.isEmpty { return name }
        let last = file.file.split(separator: "/").last.map(String.init) ?? file.file
        return String(last.split(separator: "?").first ?? Substring(last))
    }

    private static func icon(for ext: String) -> String {
        switch ext.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: ".")) {
        case "pdf": "doc.richtext"
        case "gpx", "kml", "kmz", "geojson": "map"
        case "jpg", "jpeg", "png", "heic", "webp": "photo"
        default: "doc"
        }
    }

    /// "60.124° N, 6.740° E"
    private static func format(_ c: CLLocationCoordinate2D) -> String {
        let lat = abs(c.latitude).formatted(.number.precision(.fractionLength(3)))
        let lon = abs(c.longitude).formatted(.number.precision(.fractionLength(3)))
        return "\(lat)° \(c.latitude >= 0 ? "N" : "S"), \(lon)° \(c.longitude >= 0 ? "E" : "W")"
    }

    private func coordinate(_ place: Location) -> CLLocationCoordinate2D? {
        guard let lat = place.latitude.flatMap(Double.init), let lon = place.longitude.flatMap(Double.init) else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lon)
    }
}

/// A visit id as a sheet item.
private struct EditedVisit: Identifiable { let id: String }

/// The photos in a rounded card, swiped through, with the system's page dots on a capsule.
private struct PhotoCarousel: View {
    let urls: [String]

    var body: some View {
        TabView {
            ForEach(urls, id: \.self) { url in
                RemoteImage(url: url) { Rectangle().fill(Theme.Tone.teal.fill) }
            }
        }
        .tabViewStyle(.page(indexDisplayMode: urls.count > 1 ? .always : .never))
        .indexViewStyle(.page(backgroundDisplayMode: .always))
        .frame(height: 210)
        .clipShape(.rect(cornerRadius: 22, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(.white.opacity(0.6)))
        .shadow(color: Color(light: 0x14465A, dark: 0x000000).opacity(0.12), radius: 11, y: 6)
        .accessibilityLabel(urls.count == 1 ? "Photo" : "\(urls.count) photos")
    }
}

/// Tags in a row that wraps when the text is large.
private struct FlowTags<Content: View>: View {
    @ViewBuilder let content: Content
    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 6) { content }
            VStack(alignment: .leading, spacing: 6) { content }
        }
    }
}

private struct RowSeparator: View {
    var body: some View {
        Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, 56)
    }
}

/// A row of the details card: a soft badge, its name, and its value on the trailing side.
private struct DetailRow<Value: View>: View {
    let systemImage: String
    let tone: Theme.Tone
    let title: String
    @ViewBuilder let value: Value

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 12) {
                ToneBadge(systemImage: systemImage, tone: tone)
                Text(title).foregroundStyle(Theme.ink)
                Spacer(minLength: 8)
                value.foregroundStyle(Theme.muted).lineLimit(1)
            }
            HStack(alignment: .top, spacing: 12) {
                ToneBadge(systemImage: systemImage, tone: tone)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).foregroundStyle(Theme.ink)
                    value.foregroundStyle(Theme.muted)
                }
                Spacer(minLength: 0)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .frame(minHeight: 52)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}

/// The collections a place is in, when it is in more than one.
private struct PlaceCollections: View {
    let placeName: String
    let collections: [UltraSlimCollection]

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                ForEach(Array(collections.enumerated()), id: \.element.id) { index, collection in
                    NavigationLink {
                        TripView(collectionId: collection.id, name: collection.name, subtitle: dates(collection))
                    } label: {
                        HStack(spacing: 12) {
                            ToneBadge(systemImage: "rectangle.stack", tone: .mint)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(collection.name).foregroundStyle(Theme.ink)
                                Text(dates(collection)).font(.footnote).foregroundStyle(Theme.muted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
                        }
                        .padding(.horizontal, 14)
                        .frame(minHeight: 58)
                        .overlay(alignment: .bottom) {
                            if index < collections.count - 1 { Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, 60) }
                        }
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                }
            }
            .mistCard()
            .padding(16)
        }
        .mistBackground()
        .navigationTitle("Collections")
        .navigationSubtitle(placeName)
        .navigationBarTitleDisplayMode(.inline)
    }
}
