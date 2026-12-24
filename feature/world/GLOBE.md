# Android World globe

The globe reads the full country list, including countries hidden by list filters.
It fills the available area (fitting the short side at scale 1), uses the active
Material 3 Expressive colour scheme, supports one-finger flick decay and spring-animated
Reset, and preserves its camera when returning from a country on both phones and tablets.
A tap resolves a two-letter code against the current server response and opens
the same detail screen as the list. Water and unmatched codes do nothing.

"Find a country" searches the same full list by name, capital or two-letter code and
opens the same detail screen. It reaches the countries that are too small to tap.

## Rebuild the map

The checked-in asset uses public-domain [Natural Earth](https://www.naturalearthdata.com/)
1:50m Admin 0 map units. From the repository root, using Python 3.13 and Pillow 12.2.0
in a virtual environment, run

```sh
python -m pip install Pillow==12.2.0
curl -fL https://raw.githubusercontent.com/nvkelso/natural-earth-vector/ca96624a56bd078437bca8184e78163e5039ad19/geojson/ne_50m_admin_0_map_units.geojson -o /tmp/map-units.geojson
python feature/world/earth.py /tmp/map-units.geojson
./gradlew :feature:world:testDebugUnitTest
```

The generator checks the input SHA-256. The Android build expands earth.bin.gz
to assets/earth.bin. The first 512 bytes contain 256 two-byte codes. The
remaining 4096 × 2048 bytes index that table, starting at the northwest corner.
Rendering and picking share the same pixels.

## Coverage

GlobeCoverageTest uses the iso2 fields from [countries.json v5.2.0](https://github.com/dr5hn/countries-states-cities-database/blob/v5.2.0/json/countries.json),
the dataset pinned by [AdventureLog v0.14.0](https://github.com/seanmorley15/AdventureLog/blob/v0.14.0/backend/server/main/settings.py).
Update the fixture and review both set differences when that dataset changes.

Of 250 codes, 246 have pixels. Use "Find a country" for Bouvet Island (BV),
Gibraltar (GI), Monaco (MC) and the US Minor Outlying Islands (UM). Monaco
has a table entry but no surviving pixel at this resolution. Other small
territories can be difficult to tap. Natural Earth boundaries are approximate.

The generator uses ISO_A2_EH, maps Somaliland to SO and Northern Cyprus to CY,
and leaves Siachen Glacier (??) and water (--) unselectable.

## Device checks

- Try light and dark themes, rotate, pinch, flick and reset. Test a phone (portrait and landscape) and a wide window (two-pane tablet).
- Background and foreground the app while the globe is open to verify it re-renders instead of showing blank.
- Tap a country on the globe and press Back (including predictive back on a phone) to verify it returns to the globe at the same camera.
- Tap a country, change its first or last visit and reopen the globe from World.
- Find Monaco by name and by MC, open it and press Back to return to the globe. Press Back from the search to return to the globe.
- Check that the existing map and filtered country list still work.
- On devices without hardware acceleration, OpenGL ES 2, high precision fragment
  shaders or 4096-wide textures, check that World remains usable.
