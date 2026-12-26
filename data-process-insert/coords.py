"""
Coordinate helpers for SafePath street segments and incidents.

Seattle street_segments.gis_mid_x / gis_mid_y are stored in Washington
State Plane North, NAD83, US survey feet (EPSG:2285). Crime incidents use
WGS84 blurred_latitude / blurred_longitude. This module detects which
system a pair uses and converts State Plane feet to WGS84 with a
Lambert Conformal Conic (2SP) implementation on the GRS80 ellipsoid.
"""

from __future__ import annotations

import math
from typing import Iterable, List, Optional, Sequence, Tuple

# GRS80 / NAD83
_A = 6378137.0
_F = 1.0 / 298.257222101
_E2 = _F * (2.0 - _F)
_E = math.sqrt(_E2)

# EPSG:2285 NAD83 / Washington North (ftUS)
_LAT0 = math.radians(47.0)
_LON0 = math.radians(-(120.0 + 50.0 / 60.0))  # 120°50' W
_LAT1 = math.radians(48.0 + 44.0 / 60.0)  # 48°44' N
_LAT2 = math.radians(47.5)  # 47°30' N
_US_SURVEY_FOOT_M = 1200.0 / 3937.0
_FALSE_EASTING_M = 500000.0
_FALSE_NORTHING_M = 0.0

_EARTH_RADIUS_METERS = 6_371_000.0


def _m(phi: float) -> float:
    sin_phi = math.sin(phi)
    return math.cos(phi) / math.sqrt(1.0 - _E2 * sin_phi * sin_phi)


def _t(phi: float) -> float:
    sin_phi = math.sin(phi)
    return math.tan(math.pi / 4.0 - phi / 2.0) / (
        ((1.0 - _E * sin_phi) / (1.0 + _E * sin_phi)) ** (_E / 2.0)
    )


_M1 = _m(_LAT1)
_M2 = _m(_LAT2)
_T0 = _t(_LAT0)
_T1 = _t(_LAT1)
_T2 = _t(_LAT2)
_N = (math.log(_M1) - math.log(_M2)) / (math.log(_T1) - math.log(_T2))
_F_CONST = _M1 / (_N * (_T1 ** _N))
_R0 = _A * _F_CONST * (_T0 ** _N)


def looks_like_wgs84(lat: float, lon: float) -> bool:
    """Return True when a pair is within geographic degree bounds."""
    try:
        lat_f = float(lat)
        lon_f = float(lon)
    except (TypeError, ValueError):
        return False
    if not (math.isfinite(lat_f) and math.isfinite(lon_f)):
        return False
    return abs(lat_f) <= 90.0 and abs(lon_f) <= 180.0


def looks_like_state_plane_feet(x: float, y: float) -> bool:
    """Return True when a pair looks like projected US-foot coordinates."""
    try:
        x_f = float(x)
        y_f = float(y)
    except (TypeError, ValueError):
        return False
    if not (math.isfinite(x_f) and math.isfinite(y_f)):
        return False
    return abs(x_f) > 180.0 or abs(y_f) > 90.0


def wgs84_to_state_plane(lat: float, lon: float) -> Tuple[float, float]:
    """
    Forward EPSG:2285 conversion.

    Returns (easting_ft, northing_ft) in US survey feet.
    """
    phi = math.radians(float(lat))
    lam = math.radians(float(lon))
    r = _A * _F_CONST * (_t(phi) ** _N)
    theta = _N * (lam - _LON0)
    x_m = _FALSE_EASTING_M + r * math.sin(theta)
    y_m = _FALSE_NORTHING_M + _R0 - r * math.cos(theta)
    return x_m / _US_SURVEY_FOOT_M, y_m / _US_SURVEY_FOOT_M


def state_plane_to_wgs84(x_ft: float, y_ft: float) -> Tuple[float, float]:
    """
    Inverse EPSG:2285 conversion.

    Returns (latitude, longitude) in WGS84 degrees. NAD83 and WGS84 are
    treated as equivalent at the meter-level accuracy needed here.
    """
    x_m = float(x_ft) * _US_SURVEY_FOOT_M
    y_m = float(y_ft) * _US_SURVEY_FOOT_M
    dx = x_m - _FALSE_EASTING_M
    dy = _R0 - (y_m - _FALSE_NORTHING_M)
    r = math.copysign(math.hypot(dx, dy), _N)
    if r == 0.0:
        return math.degrees(_LAT0), math.degrees(_LON0)

    t_prime = (r / (_A * _F_CONST)) ** (1.0 / _N)
    theta = math.atan2(dx, dy)
    lam = theta / _N + _LON0

    phi = math.pi / 2.0 - 2.0 * math.atan(t_prime)
    for _ in range(12):
        sin_phi = math.sin(phi)
        phi = math.pi / 2.0 - 2.0 * math.atan(
            t_prime * (((1.0 - _E * sin_phi) / (1.0 + _E * sin_phi)) ** (_E / 2.0))
        )

    return math.degrees(phi), math.degrees(lam)


def to_wgs84(x_or_lon: float, y_or_lat: float) -> Tuple[float, float]:
    """
    Normalize a stored pair to WGS84 (latitude, longitude).

    gis_mid_x / gis_mid_y are interpreted as (lon, lat) when they already
    look like WGS84, otherwise as State Plane (easting, northing) feet.
    """
    x = float(x_or_lon)
    y = float(y_or_lat)
    if looks_like_wgs84(y, x):
        return y, x
    if looks_like_state_plane_feet(x, y):
        return state_plane_to_wgs84(x, y)
    raise ValueError(f"Unrecognized coordinate pair: ({x_or_lon}, {y_or_lat})")


def haversine_meters(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """Great-circle distance in meters."""
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    d_phi = math.radians(lat2 - lat1)
    d_lam = math.radians(lon2 - lon1)
    a = (
        math.sin(d_phi / 2.0) ** 2
        + math.cos(phi1) * math.cos(phi2) * math.sin(d_lam / 2.0) ** 2
    )
    return 2.0 * _EARTH_RADIUS_METERS * math.asin(min(1.0, math.sqrt(a)))


def convert_midpoints_to_wgs84(
    xs: Sequence[float], ys: Sequence[float]
) -> Tuple[List[Optional[float]], List[Optional[float]]]:
    """Convert parallel midpoint arrays to WGS84 latitude/longitude lists."""
    lats: List[Optional[float]] = []
    lons: List[Optional[float]] = []
    for x, y in zip(xs, ys):
        try:
            lat, lon = to_wgs84(x, y)
        except (TypeError, ValueError):
            lats.append(None)
            lons.append(None)
            continue
        lats.append(lat)
        lons.append(lon)
    return lats, lons


def round_trip_error_meters(lat: float, lon: float) -> float:
    """Forward-then-inverse error for a WGS84 point, in meters."""
    x_ft, y_ft = wgs84_to_state_plane(lat, lon)
    lat2, lon2 = state_plane_to_wgs84(x_ft, y_ft)
    return haversine_meters(lat, lon, lat2, lon2)
