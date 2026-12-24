import SwiftUI

/// Over a page the server could not refresh: what is on screen may lack the last changes. In the
/// page and not an alert, which came up in the middle of a pull and left the page pulled down.
struct StaleNotice: View {
    let title: String
    let reason: String
    let retry: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            ToneBadge(systemImage: "wifi.exclamationmark", tone: .amber, size: 34)
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink)
                Text(reason).font(.footnote).foregroundStyle(Theme.muted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .combine)
            Button("Try again", action: retry)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(Theme.accent)
        }
        .padding(14)
        .mistCard()
    }
}
