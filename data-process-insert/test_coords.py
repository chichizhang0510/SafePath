"""Unit tests for EPSG:2285 / WGS84 conversion helpers."""

from __future__ import annotations

import math
import unittest

from coords import (
    haversine_meters,
    looks_like_state_plane_feet,
    looks_like_wgs84,
    round_trip_error_meters,
    state_plane_to_wgs84,
    to_wgs84,
    wgs84_to_state_plane,
)


# Known Seattle landmarks used as conversion fixtures.
DOWNTOWN_SEATTLE = (47.6062, -122.3321)
SPACE_NEEDLE = (47.6205, -122.3493)
UNIVERSITY_DISTRICT = (47.6615, -122.3130)
SEATTLE_POINTS = (DOWNTOWN_SEATTLE, SPACE_NEEDLE, UNIVERSITY_DISTRICT)


class CoordinateDetectionTests(unittest.TestCase):
    def test_wgs84_seattle_pair(self) -> None:
        lat, lon = DOWNTOWN_SEATTLE
        self.assertTrue(looks_like_wgs84(lat, lon))
        self.assertFalse(looks_like_state_plane_feet(lon, lat))

    def test_state_plane_feet_pair(self) -> None:
        x_ft, y_ft = wgs84_to_state_plane(*DOWNTOWN_SEATTLE)
        self.assertTrue(looks_like_state_plane_feet(x_ft, y_ft))
        self.assertFalse(looks_like_wgs84(y_ft, x_ft))


class StatePlaneConversionTests(unittest.TestCase):
    def test_downtown_seattle_projects_to_washington_north_feet(self) -> None:
        x_ft, y_ft = wgs84_to_state_plane(*DOWNTOWN_SEATTLE)
        # EPSG:2285 Seattle eastings/northings sit near 1.26e6 / 2.2e5 US feet.
        self.assertGreater(x_ft, 1.20e6)
        self.assertLess(x_ft, 1.32e6)
        self.assertGreater(y_ft, 2.10e5)
        self.assertLess(y_ft, 2.40e5)

    def test_round_trip_within_five_meters(self) -> None:
        for lat, lon in SEATTLE_POINTS:
            with self.subTest(lat=lat, lon=lon):
                self.assertLess(round_trip_error_meters(lat, lon), 5.0)

    def test_inverse_recovers_downtown_seattle(self) -> None:
        x_ft, y_ft = wgs84_to_state_plane(*DOWNTOWN_SEATTLE)
        lat, lon = state_plane_to_wgs84(x_ft, y_ft)
        self.assertAlmostEqual(lat, DOWNTOWN_SEATTLE[0], places=5)
        self.assertAlmostEqual(lon, DOWNTOWN_SEATTLE[1], places=5)
        self.assertLess(
            haversine_meters(lat, lon, DOWNTOWN_SEATTLE[0], DOWNTOWN_SEATTLE[1]),
            5.0,
        )

    def test_to_wgs84_converts_state_plane_and_leaves_degrees(self) -> None:
        x_ft, y_ft = wgs84_to_state_plane(*SPACE_NEEDLE)
        lat, lon = to_wgs84(x_ft, y_ft)
        self.assertLess(haversine_meters(lat, lon, *SPACE_NEEDLE), 5.0)

        lat_deg, lon_deg = SPACE_NEEDLE
        kept_lat, kept_lon = to_wgs84(lon_deg, lat_deg)
        self.assertEqual(kept_lat, lat_deg)
        self.assertEqual(kept_lon, lon_deg)

    def test_known_points_are_finite(self) -> None:
        for lat, lon in SEATTLE_POINTS:
            x_ft, y_ft = wgs84_to_state_plane(lat, lon)
            self.assertTrue(math.isfinite(x_ft) and math.isfinite(y_ft))


if __name__ == "__main__":
    unittest.main()
