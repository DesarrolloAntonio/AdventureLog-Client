import SwiftUI
import ComposeApp

/// The three sheets under Places' search, as Android splits them: Sort, Categories and Filters.
/// Sort and Categories change the list as they are tapped; Filters waits for Apply.

// MARK: - Sort

/// How Places is ordered: the field as a list with a tick, then which way, in words that fit the
/// field ("A → Z", "Newest first"). Picking a field puts it in its natural direction.
struct PlacesSortSheet: View {
    let vm: LocationsViewModel
    let filters: LocationFilters
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    VStack(spacing: 0) {
                        let fields = PlaceSort.fields
                        ForEach(fields.indices, id: \.self) { i in
                            let field = fields[i]
                            SheetChoiceRow(title: PlaceSort.name(field), systemImage: PlaceSort.icon(field),
                                           selected: filters.sortField == field, last: i == fields.count - 1) {
                                apply(field, PlaceSort.natural(field))
                            }
                        }
                    }
                    .clipShape(.rect(cornerRadius: Theme.Radius.card, style: .continuous))
                    .mistCard()

                    SheetHeading(text: "Direction")
                    let words = PlaceSort.directionWords(filters.sortField)
                    CountSegments(
                        options: [(SortDirection.ascending, words.ascending, nil), (SortDirection.descending, words.descending, nil)],
                        selection: Binding(get: { filters.sortDirection }, set: { apply(filters.sortField, $0) })
                    )
                }
                .padding(16)
            }
            .mistBackground()
            .navigationTitle("Sort")
            .navigationSubtitle("\(PlaceSort.name(filters.sortField)) · \(PlaceSort.directionWord(filters.sortField, filters.sortDirection))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
        }
        .presentationDetents([.fraction(0.8), .large])
    }

    private func apply(_ field: LocationSortField, _ direction: SortDirection) {
        vm.onFiltersChanged(filters: filters.doCopy(
            categoryNames: filters.categoryNames, sortField: field, sortDirection: direction,
            visitedFilter: filters.visitedFilter, includeCollections: filters.includeCollections
        ))
    }
}

/// Names, icons and natural directions of Places' sort fields, as Android words them.
enum PlaceSort {
    static let fields: [LocationSortField] = [.updatedAt, .visitDate, .name, .rating, .country]

    static func name(_ field: LocationSortField) -> String {
        switch field {
        case .visitDate: "Visit date"
        case .name: "Name"
        case .rating: "Rating"
        case .country: "Country"
        default: "Recently updated"
        }
    }

    /// The pill's word: "Sort: Updated".
    static func short(_ field: LocationSortField) -> String {
        field == .updatedAt ? "Updated" : name(field)
    }

    static func icon(_ field: LocationSortField) -> String {
        switch field {
        case .visitDate: "calendar"
        case .name: "textformat"
        case .rating: "star"
        case .country: "globe"
        default: "clock.arrow.circlepath"
        }
    }

    static func natural(_ field: LocationSortField) -> SortDirection {
        field == .name || field == .country ? .ascending : .descending
    }

    static func directionWord(_ field: LocationSortField, _ direction: SortDirection) -> String {
        let words = directionWords(field)
        return direction == .ascending ? words.ascending : words.descending
    }

    static func directionWords(_ field: LocationSortField) -> (ascending: String, descending: String) {
        switch field {
        case .name, .country: ("A → Z", "Z → A")
        case .rating: ("Lowest first", "Highest first")
        default: ("Oldest first", "Newest first")
        }
    }
}

// MARK: - Categories

/// Every category as a lazy list with a search on top, so a library with thousands of them is a
/// scroll and a few letters, not a wall of chips. Each row says how many places use it; a tap
/// ticks it. Long-press a row to change or delete it; New Category is at the end.
struct CategoryList: View {
    let vm: LocationsViewModel
    @Binding var selected: Set<String>
    /// Called after each tick, for sheets that apply at once.
    var onChange: (Set<String>) -> Void = { _ in }

    @State private var categories: LocationsViewModel.CategoriesState = LocationsViewModel.CategoriesStateLoading.shared
    @State private var query = ""
    @State private var editing: (id: String?, name: String, icon: String)?
    @State private var deleting: ComposeApp.Category?
    @State private var error: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            SearchField(text: $query, prompt: "Search categories")
            switch onEnum(of: categories) {
            case .loading:
                ProgressView().frame(maxWidth: .infinity).padding(.top, 30)
            case .error(let e):
                VStack(alignment: .leading, spacing: 6) {
                    Text(e.message).foregroundStyle(Theme.muted)
                    Button("Try again") { vm.retryLoadCategories() }
                }
                .padding(.top, 12)
            case .success(let s):
                let shown = s.categories.filter {
                    query.isEmpty || $0.displayName.localizedCaseInsensitiveContains(query) || $0.name.localizedCaseInsensitiveContains(query)
                }
                if shown.isEmpty {
                    Text(s.categories.isEmpty ? "No categories yet" : "No category called “\(query)”")
                        .foregroundStyle(Theme.muted).padding(.top, 12).padding(.horizontal, 4)
                } else {
                    LazyVStack(spacing: 0) {
                        ForEach(Array(shown.enumerated()), id: \.element.id) { index, category in
                            row(category, last: index == shown.count - 1)
                        }
                    }
                    .mistCard()
                }
                Button { editing = (nil, "", "") } label: {
                    Label("New Category", systemImage: "plus")
                        .font(.body.weight(.semibold))
                        .foregroundStyle(Theme.accent)
                        .padding(.horizontal, 4)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("newCategory")
            }
        }
        .task { for await c in vm.categoriesState { categories = c } }
        .task {
            for await op in vm.categoryOperationState {
                if case .error(let e) = onEnum(of: op) { error = e.message; vm.clearCategoryOperationState() }
            }
        }
        .alert(editing?.id == nil ? "New Category" : "Edit Category",
               isPresented: Binding(get: { editing != nil }, set: { if !$0 { editing = nil } })) {
            TextField("Name", text: Binding(get: { editing?.name ?? "" }, set: { editing?.name = $0 }))
            TextField("Emoji", text: Binding(get: { editing?.icon ?? "" }, set: { editing?.icon = $0 }))
            Button("Cancel", role: .cancel) {}
            Button(editing?.id == nil ? "Create" : "Save") { save() }
        }
        .confirmationDialog("Delete \(deleting?.displayName ?? "")?",
                            isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
                            titleVisibility: .visible) {
            Button("Delete Category", role: .destructive) {
                guard let category = deleting else { return }
                selected.remove(category.name)
                onChange(selected)
                vm.deleteCategory(categoryId: category.id)
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            let places = Int(deleting?.numAdventures ?? "") ?? 0
            Text(places == 0 ? "No place uses it. This can't be undone."
                 : "\(places) \(places == 1 ? "place uses" : "places use") it. This can't be undone.")
        }
        .alert(error ?? "", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private func row(_ category: ComposeApp.Category, last: Bool) -> some View {
        let on = selected.contains(category.name)
        let places = Int(category.numAdventures) ?? 0
        return Button {
            if on { selected.remove(category.name) } else { selected.insert(category.name) }
            onChange(selected)
        } label: {
            HStack(spacing: 12) {
                Text(category.icon.isEmpty ? "📍" : category.icon)
                    .font(.title3)
                    .frame(width: 40, height: 40)
                    .background(Theme.Tone.teal.fill, in: StampShape(lobes: 8, depth: 0.05))
                VStack(alignment: .leading, spacing: 1) {
                    Text(category.displayName).font(.body.weight(.semibold)).foregroundStyle(Theme.ink)
                    Text(places == 1 ? "1 place" : "\(places) places").font(.footnote).foregroundStyle(Theme.muted)
                }
                Spacer(minLength: 8)
                Image(systemName: on ? "checkmark.circle.fill" : "circle")
                    .font(.title2)
                    .foregroundStyle(on ? Theme.accent : Theme.glyph)
            }
            .padding(.horizontal, 14)
            .frame(minHeight: 60)
            .contentShape(.rect)
            .overlay(alignment: .bottom) {
                if !last { Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, 66) }
            }
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
        .contextMenu {
            Button("Edit", systemImage: "pencil") { editing = (category.id, category.displayName, category.icon) }
            Button("Delete", systemImage: "trash", role: .destructive) { deleting = category }
        }
    }

    private func save() {
        guard let edit = editing else { return }
        let name = edit.name.trimmingCharacters(in: .whitespaces)
        guard !name.isEmpty else { return }
        let typed = edit.icon.trimmingCharacters(in: .whitespaces)
        let icon = typed.isEmpty ? "📍" : String(typed.prefix(2))
        if let id = edit.id { vm.updateCategory(categoryId: id, name: name, icon: icon) } else { vm.createCategory(name: name, icon: icon) }
    }
}

/// The Category pill's sheet: the list above, ticked as it is tapped, with Clear.
struct PlacesCategorySheet: View {
    let vm: LocationsViewModel
    let filters: LocationFilters
    @State private var selected: Set<String>
    @Environment(\.dismiss) private var dismiss

    init(vm: LocationsViewModel, filters: LocationFilters) {
        self.vm = vm
        self.filters = filters
        _selected = State(initialValue: Set(filters.categoryNames))
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                CategoryList(vm: vm, selected: $selected) { apply($0) }.padding(16)
            }
            .mistBackground()
            .navigationTitle("Categories")
            .navigationSubtitle(selected.isEmpty ? "All categories" : (selected.count == 1 ? "1 selected" : "\(selected.count) selected"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Clear") { selected = []; apply([]) }.disabled(selected.isEmpty)
                }
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func apply(_ names: Set<String>) {
        vm.onFiltersChanged(filters: filters.doCopy(
            categoryNames: names.sorted(), sortField: filters.sortField, sortDirection: filters.sortDirection,
            visitedFilter: filters.visitedFilter, includeCollections: filters.includeCollections
        ))
    }
}

// MARK: - Filters

/// The Filters pill's sheet, as Android's: the categories and whether places filed in collections
/// count, applied together with Apply. The categories are a row that opens the same searchable
/// list, so this sheet stays short however many there are.
struct PlacesFiltersSheet: View {
    let vm: LocationsViewModel
    let filters: LocationFilters
    /// For their names: the filters hold the categories' keys ("nature"), not what they are called.
    var categories: [ComposeApp.Category] = []
    @State private var selected: Set<String>
    @State private var includeCollections: Bool
    @Environment(\.dismiss) private var dismiss

    init(vm: LocationsViewModel, filters: LocationFilters, categories: [ComposeApp.Category]) {
        self.vm = vm
        self.filters = filters
        self.categories = categories
        _selected = State(initialValue: Set(filters.categoryNames))
        _includeCollections = State(initialValue: filters.includeCollections)
    }

    private var pickedNames: String {
        selected.map { key in categories.first { $0.name == key }?.displayName ?? key }
            .sorted().joined(separator: ", ")
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    SheetHeading(text: "Categories")
                    NavigationLink {
                        ScrollView { CategoryList(vm: vm, selected: $selected).padding(16) }
                            .mistBackground()
                            .navigationTitle("Categories")
                            .navigationBarTitleDisplayMode(.inline)
                    } label: {
                        HStack {
                            Text(selected.isEmpty ? "All categories" : pickedNames)
                                .foregroundStyle(Theme.ink).lineLimit(2)
                            Spacer(minLength: 8)
                            Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.glyph)
                        }
                        .padding(.horizontal, 16)
                        .frame(minHeight: 52)
                        .mistCard()
                    }
                    .buttonStyle(.plain)

                    Toggle(isOn: $includeCollections) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Places in collections").font(.body.weight(.semibold)).foregroundStyle(Theme.ink)
                            Text("Show the places that belong to a collection too").font(.footnote).foregroundStyle(Theme.muted)
                        }
                    }
                    .tint(Theme.accent)
                    .padding(14)
                    .mistCard()
                }
                .padding(16)
            }
            .mistBackground()
            .navigationTitle("Filters")
            .navigationSubtitle(summary)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Apply") { apply(); dismiss() } }
                ToolbarItem(placement: .bottomBar) {
                    Button("Reset") { selected = []; includeCollections = true }
                        .disabled(selected.isEmpty && includeCollections)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private var summary: String {
        let n = selected.count + (includeCollections ? 0 : 1)
        return n == 0 ? "No filters applied" : (n == 1 ? "1 filter" : "\(n) filters")
    }

    private func apply() {
        vm.onFiltersChanged(filters: filters.doCopy(
            categoryNames: selected.sorted(), sortField: filters.sortField, sortDirection: filters.sortDirection,
            visitedFilter: filters.visitedFilter, includeCollections: includeCollections
        ))
    }
}
