# Changelog

## 1.0.1 - 2026-11-27

### Fixed
- Queue the latest Google Maps camera target until the map reports that it has loaded.
- Prevent Google Maps CameraUpdateFactory calls while OpenStreetMap is the active provider.
- Keep the OpenStreetMap map's own camera and layout-readiness handling unchanged.

### Tests
- Added regression tests for initial camera request queueing, latest-target coalescing, immediate requests after map load, and one-time queue draining.