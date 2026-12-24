import Foundation
import ComposeApp

/// A place's cover: the photo marked primary, or its first.
func primaryPhoto(_ place: Location) -> String? {
    place.images.first(where: { $0.isPrimary })?.image ?? place.images.first?.image
}

/// A calendar entry opening its trip. A transport leg or a night's stay has a title of its own,
/// and that title is not the trip's: the trip opened from one read "coche" until it loaded.
extension CalendarEvent {
    var tripName: String { collectionName.flatMap { $0.isEmpty ? nil : $0 } ?? title }

    /// The entry's own days, under the trip's title from the first frame. A subtitle that only
    /// arrives with the trip grows the large title late, and the back button lands on it.
    var days: String { DayRange(start: start, end: end)?.shortText ?? "" }

    /// Whether there is a page to open for it, as Android decides: a stay or a journey in no trip
    /// has none, and opened a trip that did not exist.
    var opens: Bool { target() != nil }
}

/// Dates as the canvas writes them, in the reader's locale: "5 – 9 September", "28 August – 3 September".
enum DayRange {
    case range(Date, Date)

    init?(start: String?, end: String?) {
        guard let s = start.flatMap(DayRange.day) else { return nil }
        self = .range(s, end.flatMap(DayRange.day) ?? s)
    }

    /// The range in the reader's own order: "5 – 9 September" in Britain or Spain, "September 5 – 9"
    /// in the US. Gluing a bare day onto a formatted date read "5–September 9" there.
    var text: String {
        guard case let .range(a, b) = self else { return "" }
        if Calendar.current.isDate(a, inSameDayAs: b) { return a.formatted(Date.FormatStyle().day().month(.wide)) }
        return (a..<b).formatted(Date.IntervalFormatStyle().day().month(.wide))
    }

    /// The canvas's short form: "5 – 9 Sep" ("Sep 5 – 9" in the US), "28 Aug – 3 Sep", and the year
    /// only when it isn't this one ("3 – 11 Jul 2026" read in 2027).
    var shortText: String {
        guard case let .range(a, b) = self else { return "" }
        let thisYear = Calendar.current.component(.year, from: .now) == Calendar.current.component(.year, from: b)
        if Calendar.current.isDate(a, inSameDayAs: b) {
            let style = Date.FormatStyle().day().month(.abbreviated)
            return b.formatted(thisYear ? style : style.year())
        }
        let style = Date.IntervalFormatStyle().day().month(.abbreviated)
        return (a..<b).formatted(thisYear ? style : style.year())
    }

    /// Nights between the first and the last day.
    var nights: Int {
        guard case let .range(a, b) = self else { return 0 }
        return max(Calendar.current.dateComponents([.day], from: a, to: b).day ?? 0, 0)
    }

    static func day(_ iso: String) -> Date? {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f.date(from: String(iso.prefix(10)))
    }
}
