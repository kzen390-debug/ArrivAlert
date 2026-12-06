# Changelog

## 1.2.0 - 2026-12-06

- Added **Road-Following Routing & Live Auto-Rerouting** (`RoutingRepository.kt`): displays actual road paths via OSRM on destination preview and live tracking, with turn-by-turn guidance banner, Drive/Walk profile toggle, and automatic off-route recalculation (>120 m).
- Enabled **Two-Finger Map Rotation** (`RotationGestureOverlay`) and added a floating **Compass Reset-North** button on the map.
- Replaced the inverted-color dark map filter with genuine **CartoDB Voyager** (clean default), **CartoDB Dark Matter** (true dark navigation basemap), and **Classic OSM**, plus a 1-tap Map Style switcher on the map and in Settings.
- Added **Offline Search** backed by Room DB v3 (`cached_places` + `MIGRATION_2_3`), searching Saved Stops, Trip Logs, cached online results, and direct `lat, lng` coordinates with zero internet required.
- Added `RoutingAndOfflineSearchTest` unit tests.

## 1.1.0 - 2026-12-06

- Added **Scheduled Trips ("Schedule for Going")**, Glassmorphism UI system, 6-point Permission Health Dashboard, slop cleanup, and GitHub Actions CI/CD.
