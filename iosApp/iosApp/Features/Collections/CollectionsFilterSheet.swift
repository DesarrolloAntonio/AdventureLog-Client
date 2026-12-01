import SwiftUI
import ComposeApp

/// Filter & sort, as Android's sheet: which trips show by where they stand (on Mine), then the
/// order as a list with a tick and which way. Every choice applies as it is tapped.
struct CollectionsFilterSheet: View {
    let vm: CollectionsViewModel
    let sort: CollectionSortOptions
    let status: TripStatus?
    /// Trip status only means something on Mine: the server's shared and archived lists are whole.
    let showsStatus: Bool
    @Environment(\.dismiss) private var dismiss

    private static let statuses: [(TripStatus?, String)] = [
        (nil, "All"), (.folder, "📁 Folder"), (.upcoming, "🚀 Upcoming"), (.inProgress, "🎯 In progress"), (.completed, "🏁 Completed"),
    ]
    private static let fields: [(CollectionSortField, String, String)] = [
        (.updatedAt, "Recently updated", "clock.arrow.circlepath"), (.startDate, "Start date", "calendar"), (.name, "Name", "textformat"),
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if showsStatus {
                        SheetHeading(text: "Trip status")
                        FlowLayout(spacing: 8) {
                            ForEach(Self.statuses.indices, id: \.self) { i in
                                let option = Self.statuses[i]
                                SheetPill(title: option.1, systemImage: status == option.0 ? "checkmark" : nil,
                                          active: status == option.0) {
                                    vm.onStatusFilterChanged(status: option.0)
                                }
                            }
                        }
                        .padding(.bottom, 6)
                    }

                    SheetHeading(text: "Sort by")
                    VStack(spacing: 0) {
                        ForEach(Self.fields.indices, id: \.self) { i in
                            let field = Self.fields[i]
                            SheetChoiceRow(title: field.1, systemImage: field.2, selected: sort.sortField == field.0,
                                           last: i == Self.fields.count - 1) {
                                apply(field.0, field.0 == .name ? .ascending : .descending)
                            }
                        }
                    }
                    .clipShape(.rect(cornerRadius: Theme.Radius.card, style: .continuous))
                    .mistCard()
                    .padding(.bottom, 6)

                    SheetHeading(text: "Direction")
                    let words = sort.sortField == .name ? ("A → Z", "Z → A") : ("Oldest first", "Newest first")
                    CountSegments(
                        options: [(SortDirection.ascending, words.0, nil), (SortDirection.descending, words.1, nil)],
                        selection: Binding(get: { sort.sortDirection }, set: { apply(sort.sortField, $0) })
                    )
                }
                .padding(16)
            }
            .mistBackground()
            .navigationTitle("Filter & sort")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Reset") {
                        vm.onStatusFilterChanged(status: nil)
                        apply(.updatedAt, .descending)
                    }
                    .disabled(status == nil && sort.sortField == .updatedAt && sort.sortDirection == .descending)
                }
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
        }
        .presentationDetents([.fraction(0.8), .large])
    }

    private func apply(_ field: CollectionSortField, _ direction: SortDirection) {
        vm.onSortOptionsChanged(options: CollectionSortOptions(sortField: field, sortDirection: direction))
    }
}

/// Lays its children out in rows, wrapping to the next when one is full: Android's FlowRow.
struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, row: CGFloat = 0, widest: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x > 0, x + size.width > width { x = 0; y += row + spacing; row = 0 }
            x += size.width + spacing
            widest = max(widest, x - spacing)
            row = max(row, size.height)
        }
        return CGSize(width: min(widest, width), height: y + row)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, row: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x > bounds.minX, x + size.width > bounds.maxX { x = bounds.minX; y += row + spacing; row = 0 }
            view.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            row = max(row, size.height)
        }
    }
}
