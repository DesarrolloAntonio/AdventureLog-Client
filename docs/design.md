# Design notes

Android only: iOS is SwiftUI and has its own design. Why the screens look the way they do, and the traps that shape is built on. The visual source is
`design/native-ui/` - the Claude Design canvas exported into the repo, one `Android-<Screen>.dc.html`
per screen in light and dark (`Main.dc.html` puts them side by side). Read it, not a picture of it:
the first attempt at the dashboard was transcribed by eye and got the hero colour, the icons and the
section structure all wrong while the markup sat there saying otherwise. (`design/dashboard-redesign.dc.html`
is the older, pre-Expressive dashboard and no longer the reference.)

## One palette, and it is yours

`primary` is `#006973`, the colour of the launcher icon, and it has been in `Color.kt` all along.
It was invisible on any modern device because **Material You was on by default**: on Android 12+
the app took its palette from the wallpaper, so it had no colour of its own. That is what "it
feels generic" meant, literally.

The default is now off (`SettingsRepositoryImpl.getUseDynamicColorsFromSettings`). The switch
stays in Settings for anyone who prefers the app to match their phone.

The redesign introduced no new colours. Its twenty-two hex values are the light scheme already in
`Color.kt`, tone for tone - `#9EEFFC` is `primaryContainer`, `#F5FAFB` is `surface`, `#CDE7EC` is
`secondaryContainer`. Use the role, never the hex, so dark theme follows.

The background is flat `surface`. It used to be a gradient mixed from three container tones, which
was right while the palette could be anything, and wrong once the cards became
`surfaceContainerLowest`: a ground that drifts leaves the same card reading as a card in one
corner and as nothing in another.

## One width per screen

`ContentColumn` (in `feature/ui`) caps a screen's content at `MaxContentWidth` (1040dp) and
centres it. Everything on a screen goes inside it - the app-bar title, the search field, the
filters, the cards - so they share a left and a right edge at every window size, and the leftover
room on a tablet becomes margin.

Capping elements individually is the mistake this replaced. It produces a screen holding a
full-bleed progress card, a 720dp search field and a three-column grid, each finding its own edge.

The shell's title takes the width of the screen under it (`CurrentScreen.contentWidth` in
`MainShell`): list-detail screens use the whole window, so a title capped at 1040dp stood out of
line with the list below it. A screen that changes its cap has to change it there too.

The dashboard is the exception: past 1000dp it becomes two columns, `MaxDashboardWidth` (1240dp)
wide, with a `DataRailWidth` (348dp) rail of numbers and dates on the right. That is the
redesign's own `minmax(0,1fr) 348px`, and it is what the empty third of a tablet is for.

## Layout traps, all found the hard way (Android)

- **A width cap on a spanned lazy-grid item does nothing.** The item is measured at an *exact*
  width and `widthIn(max = …)` coerces its own maximum back up into that fixed range. It compiles,
  it runs, the screenshot is identical. Wrap the content in a `Box(Modifier.fillMaxWidth())`,
  which absorbs the exact width and passes loose constraints down.
- **An `Image` inside `height(IntrinsicSize.Min)` reports its natural height** and grew the hero
  card to nine hundred dp. Put the image in a `Box` that carries the height instead.
- **`GridCells.Adaptive(360.dp)` needs 720dp for a second column.** Foldables sit at 674-841dp and
  fell to one. 300dp is the number that gives a foldable two.
- **A card with `enabled = false` is not "not clickable", it is greyed out and faded.** For a row
  that simply has nowhere to go, leave the card enabled and put `Modifier.clickable` on the
  content only when there is a destination.
- **Photographs get a ratio, not a height.** A fixed 250dp against a column 380dp wide on a phone
  and 340dp on a tablet is a tall card in one place and a square in the other.
- **Material's add menu does not survive a tablet being turned.** Navigation 3 moves the open page
  between the two-pane scene and its own instead of rebuilding it, a few frames after the window
  changes. The menu came through with a blank icon and crashed as it closed. Key such a piece on
  `LocalNavAnimatedContentScope.current`, not on how many panes fit.
- **A MapLibre map cannot be moved between panes either.** It crashed the app, every time on some
  pages. A pane's page goes inside `PanePage`, which tells `AppMap` (`LocalPageAboutToMove`) to
  step out for those frames; the camera keeps its place (`AppMapCamera.leftAt`).
- **Text over a photograph disappears** whenever the photograph is a bright sky. Names go under
  the image, on `surfaceContainerLowest`.

## Places filters (both platforms)

- **The Filters sheet holds categories, tags and "Places in collections".** Visited/Planned and
  the order have controls of their own on the screen, so the sheet does not ask for them again.
- **Tags are any-of,** as on the Map: a place with one of the chosen tags stays. Android shows
  them as chips with counts; iOS as a row that opens a searchable list, like Categories.
- **The server cannot filter by tag.** The list reads its filtered pages at their largest
  (1000) and keeps the tagged places; the tags offered come from the whole library, read the
  first time the sheet opens. A search keeps every filter the same way, since the search
  endpoint ignores them.
- **"Sort by country" only where the list carries countries.** 0.14's place list says nothing
  about countries, so on a 0.14 server the order is not offered (grouped, every place sat under
  "No country").

## A place with no photo

The photo's slot never goes away. Layouts must not depend on whether a place has photos, so an
empty slot keeps its size and is filled on purpose, never left looking like a failed load. That is
`LocationPlaceholder` (in `feature/ui`): a flat tonal surface with the category's emoji, or a
neutral surface with a line pin when there is no category. The fallback never invents an emoji,
because categories belong to the user. Its colours come from `placeholderColors()`, as theme
roles, so dark theme follows.

What it replaced, and why not to bring it back: a gradient that took a photograph's room and said
nothing, and before that a survey grid under a Static Maps thumbnail that never loaded (that's why
`feature/ui` no longer has a Maps key).

- **Places list card:** same size and composition. The ink changes from white on a dark scrim to
  `onSurface` on a band one tone deeper, and the card gets a hairline border. The emoji sits
  above the text band, measured rather than assumed. Where the card has its actions, the missing
  pieces are offered in place as dashed `AddChip`s ("+ Add photo", "+ Category") that open the
  editor, which is where both are set. "+ Add photo" opens it on the images section, like the
  detail page's button.
- **Home strip (`PlaceMiniCard`):** keeps its 4:3 photo slot (176dp cards; the old 72dp band was too thin to show the place), with the hairline drawn *inside* it.
  Every text line is always drawn, even when empty, so cards side by side keep one height. A row
  without a photo that would otherwise sit empty says "No category" instead.
- **Detail page:** no 300dp cover. A stand-in that tall wastes the first screen. It gets a
  `CompactPlaceBar` (back, edit, share) that stays put, and a horizontal `NoPhotoCard`. The bar
  doesn't show the name, because the page's heading right below it already does. The card's "Add
  photo" opens the editor on its images section, already expanded and scrolled to
  (`createEditRoute(…, openImages = true)`), not on "Basic Information".

Two traps from this:

- **A screen that paints its own surface must provide `LocalContentColor`.** Opened from Home,
  the detail page sits outside the tab shell, and every title without its own colour came out
  black in dark theme.
- **A shell that pads for the system bars must also `consumeWindowInsets`.** Otherwise a screen
  that pads for the status bar itself, like the compact bar, pads for it twice.

## One shape for every form (Android)

Decided by the owner on 2026-10-06 (QA CO-19), after the collection editors had grown five ways of
doing the same thing:

- **A field keeps its label when it is filled.** `StyledTextField` uses the label slot, not the
  placeholder, so "QA123" still reads as the reservation. That is why it has no fixed height.
- **Cards sit at the form's own width.** `SectionCard` adds a 16dp side margin of its own for the
  place form, whose column has none; a form that already pads its column passes `inset = 0.dp`.
  Otherwise the card comes out narrower than the rows under it.
- **Save across the form, Cancel under it**: `PrimaryButton` full width, then a full-width
  `TextButton`. Never a small pair on the left.
- **Every item form starts with a title**: "New …" or "Edit …".
- **Leaving with something typed asks first** (`rememberDiscardGuard` in `feature/ui`), on Cancel
  and on Back, with the same words everywhere: "Discard this …?" / "Discard changes?".
- **Money shows its currency**, by code, beside a neutral money icon - never a "$" over euros.
- **A section that lists something offers the "+" that adds one**, there in its heading. Inside a
  collection that includes places: the new place is created in that collection.

The view chips of a collection are cut at the screen edge on purpose: the cut is what says the row
scrolls.

## Material 3 Expressive (phase 2)

The canvas is Material 3 Expressive, built on `androidx.compose.material3` 1.5:

- **Theme:** `MaterialExpressiveTheme` with `MotionScheme.expressive()`, `AdventureShapes`, and
  Roboto Flex for everything (from `feature/ui`'s assets). `AdventureType.display(size)` is the
  canvas's condensed, heavy display face - page titles, big numbers; `AdventureType.stamp()` the
  passport-stamp lettering.
- **Navigation:** a `HorizontalFloatingToolbar` on phones that floats over the content and hides on
  scroll, a nav rail on tablets. A screen's main action sits beside it as the toolbar's FAB through
  `rememberShellAction`; a page that wants the whole screen (a place, a form) calls
  `HideShellChrome()`.
- **Shared pieces** in `feature/ui`: `SegmentedList` (rows as separate blocks, 3dp apart, outer
  corners round), `TicketCard`, `PassportChip`, `DateTile`, `PlaceRow`, `FormHeader` (Close and a
  large title). Choice rows are connected `ToggleButton`s.
- **Dropped when there is no data behind it.** Anything the canvas draws that the server cannot
  fill (a server "Found" check, a trip's region, a country strip) is left out, and the commit says
  so.

Traps from this phase:

- **Roboto Flex only narrows when its optical size is set.** Condensed width does nothing at the
  default `opsz`; `AdventureType` sets `FontVariation.opticalSizing` to the font size.
- **`ButtonGroup` crashes inside lazy lists.** Lay connected `ToggleButton`s in a `Row` with
  `ButtonGroupDefaults.connected*ButtonShapes()` and `ConnectedSpaceBetween`. Their colours are
  `ToggleButtonDefaults.colors(...)` in 1.5, not `toggleButtonColors`.
- **`ContentColumn` fills the height.** Put a fixed control above a list in a `Box` with `widthIn`
  and give the list `weight(1f)`, or the control eats the screen.
- **Google Maps tears down badly in UI tests.** Page tests use places without coordinates; map
  pieces are tested on their own.
- **A full-screen `Dialog` is a window of its own.** It needs `decorFitsSystemWindows = false` to
  reach the edges, its own background, and its own status-bar icon colour (see Settings' Legal).

## A trip's itinerary (Android)

Claude Design's 3a, the pair of iOS's 2a ("Android Itinerary" in the AdventureLog design project):
one day at a time, not every day stacked.

- **A bar of days:** connected `ToggleButton`s that scroll, Trip first, then a button per day. The
  day picked rounds off and fills in `primary` with a check, not the dark ink of the other
  groups: the owner picked teal over black for the same bar on iOS. It opens on today during
  the trip, otherwise on day 1, and the "+" adds to the day picked, so the choice lives in the
  screen, not the list.
- **A day** (`dayRows`, the same rules as iOS's `DayRows`): the stay opens and closes it (Start /
  Back to, Check-in with its time, Check-out with its deadline in the error container, All day
  at on a day with nothing else); places are numbered stops on a cookie, with photo, category,
  description and the visit's time; journeys, notes (sand, sea, mint in turn) and lists are cards
  read whole. A long press takes a row off the plan, never off the trip.
- **Between two places, a distance as the crow flies, and it says so.** The design draws drive
  times; iOS asks MapKit, but Android has no router without a paid key, and a time made up from
  the distance would be a guess dressed as a fact. Under 300 m there is none; a place without
  coordinates breaks the chain.
- **Trip** holds what belongs to no one day: the auto-build offer, trip-wide notes and lists,
  0.14's Ideas, and "Not in the plan" (places, journeys and stays on no day), each with a button
  that puts it on a day.

## Maps (Android)

Every map goes through `AppMap` (in `feature/ui`): Google Maps or MapLibre draws it, and a screen
never knows which. Settings › Appearance › "Map engine" chooses (Automatic by default); without
Google Play Services, and in the `fdroid` build, MapLibre draws everything. The Google engine is
`:feature:map-google`, which only the `play` flavor ships. See
`docs/superpowers/specs/2026-11-27-maps-engine-design.md`.

- **Zoom is Google's.** `AppMapCamera` takes Google's levels; MapLibre's sit one lower (512-wide
  tiles), and its backend converts.
- **On MapLibre a marker is a picture.** Its composable is drawn once into a bitmap, like Google's
  `MarkerComposable`: shadows do not draw, and `iconKey` must change whenever the look does. The
  picture goes into the style before the point does: one that arrives after its tile was laid out
  stays blank until the camera moves, which on a place's page it never does.
- **A dot sits on its point, a pin stands on it.** Markers hang from their bottom edge unless
  `MapMarker.centered` is set: a visited region's dot was drawn 18 dp north of its region, which
  zoomed out put Austria's in Germany.
- **World's map button turns "Visited regions" on** and reads them again, since the Map tab keeps
  what it had loaded. Opened from the toolbar, the map leaves the filter as it was (off at first).
- **No CARTO.** Its tiles need an API key since 2026 and come back watermarked; `default` and the
  CARTO styles use OpenFreeMap.
- **The attribution folds.** It opens with the map and folds to its (i) button after five seconds,
  a drag or a tap, as the OSMF attribution guidelines allow (`MapControls`). The library's own
  folds only on a drag, so on the small maps it stayed open over the logo and the pins.
- **A drag that starts on a map is the map's,** even inside a page that scrolls. The map is a hosted
  Android view, which gets its moves after the page, so the page took every vertical drag (#64).
  `AppMap` asks the view's parents not to intercept on every touch-down (`MapDrags.kt`); a page
  scrolls from outside its map. Turning the page's scrolling off instead came a frame too late.
- **MapLibre maps take no keyboard or crown input.** With those bindings on, maplibre-compose makes
  the map focusable and asks for focus on its first gesture, and a focused node scrolls itself into
  view: the first tap on a map partly off screen jumped the page (#64).
- **GPX tracks are drawn on the place's map and the trip's Map view** (`rememberTrackPolylines`),
  and the camera frames them. A place carries its track only when it came from the server: the
  track is `@Transient`, so it never rides in a navigation route, and a 0.14 server's place list
  sends no attachments. So the place page shows the list's copy at once and then reads the place
  itself (`AdventureDetailViewModel.loadLocation`).

## UI is no longer shared

Android and iOS each draw their own UI, so there is no "shared view" to keep neutral; Material is
fine on Android. See `docs/superpowers/specs/2026-11-21-native-ui-split-design.md`. The visual
design of each platform comes from Claude Design: Android in Material 3 Expressive (above), iOS in
Liquid Glass.
