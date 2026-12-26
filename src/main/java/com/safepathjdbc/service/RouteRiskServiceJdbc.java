package com.safepathjdbc.service;

import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.geo.LatLng;
import com.safepathjdbc.geo.PolylineDecoder;
import com.safepathjdbc.geo.SegmentPoint;
import com.safepathjdbc.geo.SegmentRiskLookup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Route risk analysis: decode polylines, sample points, aggregate nearest-segment risk.
 * Uses an injected {@link SegmentRiskLookup} (typically an in-memory index) — no N+1 DB.
 */
public class RouteRiskServiceJdbc {

    /** Cap points per step to keep scoring bounded for long polylines. */
    static final int MAX_POINTS_PER_STEP = 64;

    private final SegmentRiskLookup riskLookup;

    public RouteRiskServiceJdbc(SegmentRiskLookup riskLookup) {
        this.riskLookup = riskLookup;
    }

    public RouteRiskResponse analyzeRoutes(GoogleRouteRequest request) {
        List<RouteRiskResponse.RouteRisk> routeRisks = new ArrayList<>();

        if (request == null || request.getRoutes() == null) {
            return new RouteRiskResponse(routeRisks);
        }

        int routeIndex = 0;
        for (GoogleRouteRequest.Route route : request.getRoutes()) {
            routeIndex++;
            String routeName = route.getSummary() != null && !route.getSummary().isEmpty()
                ? route.getSummary()
                : "Route " + routeIndex;

            RouteRiskResponse.RouteRisk routeRisk = new RouteRiskResponse.RouteRisk();
            routeRisk.setRouteName(routeName);

            List<RouteRiskResponse.StepRisk> stepRisks = new ArrayList<>();
            double totalRouteRisk = 0.0;
            int totalSteps = 0;

            if (route.getLegs() != null) {
                for (GoogleRouteRequest.Leg leg : route.getLegs()) {
                    if (leg.getSteps() == null) continue;
                    for (GoogleRouteRequest.Step step : leg.getSteps()) {
                        RouteRiskResponse.StepRisk stepRisk = analyzeStep(step);
                        stepRisks.add(stepRisk);
                        totalRouteRisk += stepRisk.getAverageRiskScore();
                        totalSteps++;
                    }
                }
            }

            routeRisk.setStepRisks(stepRisks);
            routeRisk.setTotalSteps(totalSteps);
            routeRisk.setTotalRiskScore(totalSteps > 0 ? totalRouteRisk / totalSteps : 0.0);
            routeRisks.add(routeRisk);
        }

        return new RouteRiskResponse(routeRisks);
    }

    RouteRiskResponse.StepRisk analyzeStep(GoogleRouteRequest.Step step) {
        RouteRiskResponse.StepRisk stepRisk = new RouteRiskResponse.StepRisk();
        List<LatLng> points = extractPoints(step);

        if (points.isEmpty()) {
            stepRisk.setAverageRiskScore(0.0);
            stepRisk.setDominantRiskLabel("UNKNOWN");
            return stepRisk;
        }

        List<Double> riskScores = new ArrayList<>();
        Map<String, Integer> labelCounts = new HashMap<>();

        for (LatLng p : points) {
            Optional<SegmentPoint> nearest = riskLookup.findNearest(p.lat(), p.lng());
            if (nearest.isEmpty()) continue;
            SegmentPoint seg = nearest.get();
            if (seg.riskScore() != null) {
                riskScores.add(seg.riskScore());
            }
            String label = seg.riskLabel() != null ? seg.riskLabel() : "UNKNOWN";
            labelCounts.merge(label, 1, Integer::sum);
        }

        double avgRisk = riskScores.isEmpty()
            ? 0.0
            : riskScores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        stepRisk.setAverageRiskScore(avgRisk);

        String dominantLabel = labelCounts.entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse("UNKNOWN");
        stepRisk.setDominantRiskLabel(dominantLabel);
        return stepRisk;
    }

    static List<LatLng> extractPoints(GoogleRouteRequest.Step step) {
        List<LatLng> points = new ArrayList<>();
        if (step.getPolyline() != null && step.getPolyline().getPoints() != null) {
            String polylineStr = step.getPolyline().getPoints();
            if (!polylineStr.isEmpty() && !"encoded_polyline_string".equals(polylineStr)) {
                points.addAll(PolylineDecoder.decode(polylineStr));
            }
        }

        if (points.isEmpty()) {
            if (step.getStartLocation() != null) {
                points.add(new LatLng(step.getStartLocation().getLat(), step.getStartLocation().getLng()));
            }
            if (step.getEndLocation() != null) {
                points.add(new LatLng(step.getEndLocation().getLat(), step.getEndLocation().getLng()));
            }
        }

        return downsample(points, MAX_POINTS_PER_STEP);
    }

    static List<LatLng> downsample(List<LatLng> points, int max) {
        if (points.size() <= max) {
            return points;
        }
        List<LatLng> out = new ArrayList<>(max);
        double step = (points.size() - 1) / (double) (max - 1);
        for (int i = 0; i < max; i++) {
            out.add(points.get((int) Math.round(i * step)));
        }
        return out;
    }
}
