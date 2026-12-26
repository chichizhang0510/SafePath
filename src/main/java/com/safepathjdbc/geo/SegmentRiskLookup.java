package com.safepathjdbc.geo;

import java.util.Optional;

/**
 * Nearest street-segment risk lookup. Implementations may hit the DB or an
 * in-memory spatial index.
 */
@FunctionalInterface
public interface SegmentRiskLookup {
    Optional<SegmentPoint> findNearest(double lat, double lng);
}
