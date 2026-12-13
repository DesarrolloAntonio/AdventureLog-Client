import SwiftUI
import ComposeApp

/// Text written in Markdown, drawn as Markdown, as Android's `MarkdownText` draws it.
///
/// Descriptions and notes are written on the web, which renders them, so printing the source
/// showed people `**bold**` in asterisks and links they could not tap (issue #66). The parsing is
/// the shared `parseMarkdown`, so both platforms read the same Markdown the same way: bold,
/// italic, code, links, headings, lists and rules.
struct MarkdownText: View {
    let markdown: String
    var font: Font = .body
    var color: Color = Theme.ink

    var body: some View {
        let blocks = MarkdownKt.parseMarkdown(source: markdown)
        VStack(alignment: .leading, spacing: 8) {
            ForEach(Array(blocks.enumerated()), id: \.offset) { _, block in
                switch onEnum(of: block) {
                case .rule:
                    Divider().padding(.vertical, 4)
                case .paragraph(let p):
                    Text(Self.attributed(p.spans)).font(heading(Int(p.level)))
                case .listItem(let item):
                    HStack(alignment: .firstTextBaseline, spacing: 10) {
                        Text(item.ordered ? "\(item.index)." : "•").foregroundStyle(Theme.muted)
                        Text(Self.attributed(item.spans))
                    }
                    .font(font)
                }
            }
        }
        .foregroundStyle(color)
        .tint(Theme.accent)
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// Headings step down from the body size rather than up from a display one, as on Android:
    /// a `#` inside a card should not shout over the section it sits in.
    private func heading(_ level: Int) -> Font {
        switch level {
        case 0: font
        case 1: .title2.weight(.bold)
        case 2: .title3.weight(.bold)
        case 3: .headline
        default: font.weight(.bold)
        }
    }

    /// Markdown run together on one line, for a row's preview of a note: bold, italic and code
    /// keep their look, headings, lists and rules are flattened, and links are plain text, since
    /// the row itself is what a tap opens.
    static func preview(_ markdown: String) -> AttributedString {
        let blocks = MarkdownKt.parseMarkdown(source: markdown)
        var out = AttributedString()
        for block in blocks {
            let spans: [MarkdownSpan]
            switch onEnum(of: block) {
            case .rule: continue
            case .paragraph(let p): spans = p.spans
            case .listItem(let item): spans = item.spans
            }
            if !out.characters.isEmpty { out += AttributedString(" ") }
            out += attributed(spans, links: false)
        }
        return out
    }

    private static func attributed(_ spans: [MarkdownSpan], links: Bool = true) -> AttributedString {
        spans.reduce(into: AttributedString()) { out, span in
            var piece = AttributedString(span.text)
            var intent: InlinePresentationIntent = []
            if span.bold { intent.insert(.stronglyEmphasized) }
            if span.italic { intent.insert(.emphasized) }
            if span.code { intent.insert(.code) }
            if !intent.isEmpty { piece.inlinePresentationIntent = intent }
            // Web pages only: the server keeps whatever was typed in a note.
            if links, let link = span.link, WebLinksKt.isWebLink(url: link),
               let url = URL(string: link.trimmingCharacters(in: .whitespaces)) {
                piece.link = url
                piece.underlineStyle = .single
            }
            out += piece
        }
    }
}
