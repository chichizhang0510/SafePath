package com.safepathjdbc.util;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.model.StreetSegmentRisk;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory grid index of street-segment midpoints. Loaded once and refreshed
 * after a successful risk-score ETL so route evaluation does not open a
 * database connection per polyline vertex.
 */
public final class SpatialSegmentIndex {
    private static final double CELL_FEET = 500.0;
    private static final double MAX_MATCH_FEET = 820.0; // ~250 meters
    private static final Object LOCK = new Object();

    private static volatile Map<Long, List<StreetSegmentRisk>> grid = Map.of();
    private static volatile int size = 0;
    private static volatile long loadedAtMs = 0L;
    private static volatile boolean loaded = false;

    private SpatialSegmentIndex() {}

    public static void ensureLoaded(StreetSegmentRiskDao dao) throws SQLException {
        if (loaded && System.currentTimeMillis() - loadedAtMs < 15 * 60_000L) {
            return;
        }
        synchronized (LOCK) {
            if (loaded && System.currentTimeMillis() - loadedAtMs < 15 * 60_000L) {
                return;
            }
            reload(dao);
        }
    }

    public static void reload(StreetSegmentRiskDao dao) throws SQLException {
        List<StreetSegmentRisk> all = dao.findAllWithStreet();
        replace(all);
    }

    public static void replace(List<StreetSegmentRisk> segments) {
        Map<Long, List<StreetSegmentRisk>> next = new HashMap<>();
        int count = 0;
        if (segments != null) {
            for (StreetSegmentRisk segment : segments) {
                if (segment.getStatePlaneX() == null || segment.getStatePlaneY() == null) {
                    continue;
                }
                long key = cellKey(segment.getStatePlaneX(), segment.getStatePlaneY());
                next.computeIfAbsent(key, k -> new ArrayList<>()).add(segment);
                count++;
            }
        }
        synchronized (LOCK) {
            grid = next;
            size = count;
            loadedAtMs = System.currentTimeMillis();
            loaded = true;
        }
    }

    public static void invalidate() {
        synchronized (LOCK) {
            grid = Map.of();
            size = 0;
            loadedAtMs = 0L;
            loaded = false;
        }
    }

    public static int size() {
        return size;
    }

    public static StreetSegmentRisk findNearest(double lat, double lon) {
        if (!InputValidator.isValidLatitude(lat) || !InputValidator.isValidLongitude(lon)) {
            return null;
        }
        double[] plane = CoordinateConverter.wgs84ToStatePlane(lat, lon);
        return findNearestStatePlane(plane[0], plane[1], MAX_MATCH_FEET);
    }

    public static StreetSegmentRisk findNearestStatePlane(double x, double y, double maxFeet) {
        Map<Long, List<StreetSegmentRisk>> snapshot = grid;
        if (snapshot.isEmpty()) {
            return null;
        }
        int cellRadius = Math.max(1, (int) Math.ceil(maxFeet / CELL_FEET));
        int cx = cell(x);
        int cy = cell(y);
        StreetSegmentRisk best = null;
        double bestDist = maxFeet;
        for (int dx = -cellRadius; dx <= cellRadius; dx++) {
            for (int dy = -cellRadius; dy <= cellRadius; dy++) {
                List<StreetSegmentRisk> bucket = snapshot.get(pack(cx + dx, cy + dy));
                if (bucket == null) {
                    continue;
                }
                for (StreetSegmentRisk candidate : bucket) {
                    double dist = CoordinateConverter.distanceFeet(
                        x, y, candidate.getStatePlaneX(), candidate.getStatePlaneY());
                    if (dist <= bestDist) {
                        bestDist = dist;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    private static long cellKey(double x, double y) {
        return pack(cell(x), cell(y));
    }

    private static int cell(double value) {
        return (int) Math.floor(value / CELL_FEET);
    }

    private static long pack(int x, int y) {
        return (((long) x) << 32) ^ (y & 0xffffffffL);
    }
}
