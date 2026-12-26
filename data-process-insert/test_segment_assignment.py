"""Synthetic tests for State Plane conversion and nearest-segment assignment."""

from __future__ import annotations

import unittest
from datetime import datetime, timedelta, timezone

import pandas as pd

from coords import haversine_meters, looks_like_wgs84, wgs84_to_state_plane
from segment_risk_clustering import (
    MAX_ASSIGNMENT_DISTANCE_METERS,
    assign_incidents_to_segments,
    normalize_segment_coordinates,
)


DOWNTOWN = (47.6062, -122.3321)
SPACE_NEEDLE = (47.6205, -122.3493)
# Roughly 1 km north of downtown, well beyond the 250 m assignment cutoff.
FAR_FROM_DOWNTOWN = (47.6160, -122.3321)


def _state_plane_segment(unitid: str, lat: float, lon: float) -> dict:
    x_ft, y_ft = wgs84_to_state_plane(lat, lon)
    return {
        "unitid": unitid,
        "onstreet": unitid,
        "seglength": 100.0,
        "gis_mid_x": x_ft,
        "gis_mid_y": y_ft,
    }


class SegmentAssignmentTests(unittest.TestCase):
    def test_state_plane_midpoints_convert_before_assignment(self) -> None:
        raw_segments = pd.DataFrame(
            [
                _state_plane_segment("downtown", *DOWNTOWN),
                _state_plane_segment("needle", *SPACE_NEEDLE),
            ]
        )
        self.assertFalse(
            looks_like_wgs84(
                raw_segments.loc[0, "gis_mid_y"],
                raw_segments.loc[0, "gis_mid_x"],
            )
        )

        segments = normalize_segment_coordinates(raw_segments)
        self.assertEqual(len(segments), 2)
        for _, row in segments.iterrows():
            self.assertTrue(looks_like_wgs84(row["latitude"], row["longitude"]))

        downtown_row = segments.loc[segments["unitid"] == "downtown"].iloc[0]
        self.assertLess(
            haversine_meters(
                downtown_row["latitude"],
                downtown_row["longitude"],
                DOWNTOWN[0],
                DOWNTOWN[1],
            ),
            5.0,
        )

        now = datetime.now(timezone.utc).replace(tzinfo=None)
        incidents = pd.DataFrame(
            [
                {
                    "report_number": "near-downtown",
                    "offense_date": now - timedelta(days=1),
                    "latitude": DOWNTOWN[0] + 0.0002,
                    "longitude": DOWNTOWN[1] + 0.0002,
                },
                {
                    "report_number": "near-needle",
                    "offense_date": now - timedelta(days=2),
                    "latitude": SPACE_NEEDLE[0],
                    "longitude": SPACE_NEEDLE[1],
                },
            ]
        )

        assignments = assign_incidents_to_segments(segments, incidents)
        self.assertEqual(list(assignments["unitid"]), ["downtown", "needle"])

    def test_wgs84_midpoints_are_left_unchanged(self) -> None:
        raw_segments = pd.DataFrame(
            [
                {
                    "unitid": "already-wgs84",
                    "onstreet": "1st Ave",
                    "seglength": 80.0,
                    "gis_mid_x": DOWNTOWN[1],
                    "gis_mid_y": DOWNTOWN[0],
                }
            ]
        )
        segments = normalize_segment_coordinates(raw_segments)
        self.assertAlmostEqual(segments.loc[0, "latitude"], DOWNTOWN[0])
        self.assertAlmostEqual(segments.loc[0, "longitude"], DOWNTOWN[1])

    def test_assignments_farther_than_250_meters_are_dropped(self) -> None:
        segments = normalize_segment_coordinates(
            pd.DataFrame([_state_plane_segment("downtown", *DOWNTOWN)])
        )
        far_distance = haversine_meters(
            DOWNTOWN[0], DOWNTOWN[1], FAR_FROM_DOWNTOWN[0], FAR_FROM_DOWNTOWN[1]
        )
        self.assertGreater(far_distance, MAX_ASSIGNMENT_DISTANCE_METERS)

        incidents = pd.DataFrame(
            [
                {
                    "report_number": "too-far",
                    "offense_date": datetime.now(timezone.utc).replace(tzinfo=None)
                    - timedelta(days=1),
                    "latitude": FAR_FROM_DOWNTOWN[0],
                    "longitude": FAR_FROM_DOWNTOWN[1],
                }
            ]
        )
        assignments = assign_incidents_to_segments(segments, incidents)
        self.assertTrue(assignments.empty)


if __name__ == "__main__":
    unittest.main()
