package com.safepathjdbc.geo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Grid-backed nearest-neighbor index over State Plane midpoints.
 * Thread-safe for concurrent reads after {@link #rebuild(List)} completes.
 */
public final class SegmentRiskIndex implements SegmentRiskLookup {

    private final double searchRadius;
    private final double cellSize;

    private volatile IndexSnapshot snapshot = IndexSnapshot.empty();

    public SegmentRiskIndex(double searchRadiusStatePlane, double gridCellSize) {
        if (searchRadiusStatePlane <= 0 || gridCellSize <= 0) {
            throw new IllegalArgumentException("searchRadius and gridCellSize must be positive");
        }
        this.searchRadius = searchRadiusStatePlane;
        this.cellSize = gridCellSize;
    }

    public void rebuild(List<SegmentPoint> points) {
        if (points == null || points.isEmpty()) {
            snapshot = IndexSnapshot.empty();
            return;
        }
        Map<Long, List<SegmentPoint>> grid = new HashMap<>();
        for (SegmentPoint p : points) {
            long key = cellKey(p.statePlaneX(), p.statePlaneY());
            grid.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
        }
        // Freeze lists
        Map<Long, List<SegmentPoint>> frozen = new HashMap<>(grid.size());
        for (Map.Entry<Long, List<SegmentPoint>> e : grid.entrySet()) {
            frozen.put(e.getKey(), List.copyOf(e.getValue()));
        }
        snapshot = new IndexSnapshot(Collections.unmodifiableMap(frozen), points.size());
    }

    public int size() {
        return snapshot.size();
    }

    @Override
    public Optional<SegmentPoint> findNearest(double lat, double lng) {
        IndexSnapshot snap = this.snapshot;
        if (snap.isEmpty()) {
            return Optional.empty();
        }
        double x = CoordinateConverter.lngToStatePlaneX(lng);
        double y = CoordinateConverter.latToStatePlaneY(lat);
        double radiusSq = searchRadius * searchRadius;

        int cellRadius = (int) Math.ceil(searchRadius / cellSize);
        int cx = (int) Math.floor(x / cellSize);
        int cy = (int) Math.floor(y / cellSize);

        SegmentPoint best = null;
        double bestDistSq = Double.POSITIVE_INFINITY;

        for (int dx = -cellRadius; dx <= cellRadius; dx++) {
            for (int dy = -cellRadius; dy <= cellRadius; dy++) {
                List<SegmentPoint> bucket = snap.grid().get(pack(cx + dx, cy + dy));
                if (bucket == null) continue;
                for (SegmentPoint p : bucket) {
                    double ddx = p.statePlaneX() - x;
                    double ddy = p.statePlaneY() - y;
                    double distSq = ddx * ddx + ddy * ddy;
                    if (distSq <= radiusSq && distSq < bestDistSq) {
                        bestDistSq = distSq;
                        best = p;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private long cellKey(double x, double y) {
        int cx = (int) Math.floor(x / cellSize);
        int cy = (int) Math.floor(y / cellSize);
        return pack(cx, cy);
    }

    private static long pack(int cx, int cy) {
        return (((long) cx) << 32) ^ (cy & 0xffffffffL);
    }

    private record IndexSnapshot(Map<Long, List<SegmentPoint>> grid, int size) {
        static IndexSnapshot empty() {
            return new IndexSnapshot(Map.of(), 0);
        }

        boolean isEmpty() {
            return size == 0;
        }
    }
}
