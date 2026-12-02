import SwiftUI

/// The five tabs, as Android has them: Home, Places, Collections, Map and World. Search is not a
/// tab: Home opens it from its own bar. Each tab keeps its own navigation stack; switching tabs
/// keeps where each one was.
enum AppTab: Hashable { case home, places, collections, map, world }

struct MainTabView: View {
    @State private var selection: AppTab = .home

    var body: some View {
        TabView(selection: $selection) {
            Tab("Home", systemImage: "house", value: .home) {
                NavigationStack { HomeView(open: { selection = $0 }) }
            }
            Tab("Places", systemImage: "mappin.and.ellipse", value: .places) {
                NavigationStack { PlacesView() }
            }
            Tab("Collections", systemImage: "rectangle.stack", value: .collections) {
                NavigationStack { CollectionsView() }
            }
            Tab("Map", systemImage: "map", value: .map) {
                NavigationStack { MapScreen() }
            }
            Tab("World", systemImage: "globe", value: .world) {
                NavigationStack { WorldView(openMap: { selection = .map }) }
            }
        }
        .tint(Theme.accent)
    }
}
