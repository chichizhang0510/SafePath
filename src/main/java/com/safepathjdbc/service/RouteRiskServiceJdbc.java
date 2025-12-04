package com.safepathjdbc.service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.PolylineDecoder;

/**
 * Pure JDBC version of route risk analysis service,
 * logic reference RouteRiskServiceImpl in Spring Boot.
 */
public class RouteRiskServiceJdbc {

    private final StreetSegmentRiskDao riskDao = new StreetSegmentRiskDao();

    public RouteRiskResponse analyzeRoutes(GoogleRouteRequest request) throws SQLException {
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
                    if (leg.getSteps() != null) {
                        for (GoogleRouteRequest.Step step : leg.getSteps()) {
                            RouteRiskResponse.StepRisk stepRisk = analyzeStep(step);
                            stepRisks.add(stepRisk);
                            totalRouteRisk += stepRisk.getAverageRiskScore();
                            totalSteps++;
                        }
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

    /**
     * 分析单个 step：解码 polyline，按点取最近路段的风险分数。
     */
    private RouteRiskResponse.StepRisk analyzeStep(GoogleRouteRequest.Step step) throws SQLException {
        RouteRiskResponse.StepRisk stepRisk = new RouteRiskResponse.StepRisk();

        // 解码 polyline
        List<PolylineDecoder.LatLng> points = new ArrayList<>();
        if (step.getPolyline() != null && step.getPolyline().getPoints() != null) {
            String polylineStr = step.getPolyline().getPoints();
            // Only try to decode if it's not empty or a placeholder
            if (!polylineStr.isEmpty() && !polylineStr.equals("encoded_polyline_string")) {
                try {
                    points = PolylineDecoder.decode(polylineStr);
                } catch (Exception e) {
                    // Polyline decode failed, will fall back to start/end locations
                    System.err.println("Warning: Failed to decode polyline: " + e.getMessage());
                }
            }
        }

        // 如果没有 polyline，用起点/终点兜底
        if (points.isEmpty()) {
            if (step.getStartLocation() != null) {
                points.add(new PolylineDecoder.LatLng(
                    step.getStartLocation().getLat(),
                    step.getStartLocation().getLng()
                ));
            }
            if (step.getEndLocation() != null) {
                points.add(new PolylineDecoder.LatLng(
                    step.getEndLocation().getLat(),
                    step.getEndLocation().getLng()
                ));
            }
        }

        if (points.isEmpty()) {
            stepRisk.setAverageRiskScore(0.0);
            stepRisk.setDominantRiskLabel("UNKNOWN");
            return stepRisk;
        }

        List<Double> riskScores = new ArrayList<>();
        Map<String, Integer> labelCounts = new HashMap<>();

        for (PolylineDecoder.LatLng p : points) {
            StreetSegmentRisk risk = riskDao.findNearestSegment(p.lat, p.lng);
            if (risk != null && risk.getRiskScore() != null) {
                riskScores.add(risk.getRiskScore());
                String label = risk.getRiskLabel() != null ? risk.getRiskLabel() : "UNKNOWN";
                labelCounts.put(label, labelCounts.getOrDefault(label, 0) + 1);
            }
        }

        double avgRisk;
        if (riskScores.isEmpty()) {
            avgRisk = 0.0;
        } else {
            avgRisk = riskScores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        }
        stepRisk.setAverageRiskScore(avgRisk);

        String dominantLabel = labelCounts.entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse("UNKNOWN");
        stepRisk.setDominantRiskLabel(dominantLabel);

        return stepRisk;
    }
}


