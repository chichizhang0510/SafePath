package com.safepathjdbc.service;

import com.safepathjdbc.config.AppConfig;
import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.PolylineDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Scores Google Directions routes against nearest street-segment risk records.
 * Missing geographic matches are treated as UNKNOWN — never coerced to 0.0 risk.
 */
public class RouteRiskServiceJdbc {

    private static final Logger log = LoggerFactory.getLogger(RouteRiskServiceJdbc.class);

    private final StreetSegmentRiskDao riskDao;

    public RouteRiskServiceJdbc() {
        this(new StreetSegmentRiskDao());
    }

    public RouteRiskServiceJdbc(StreetSegmentRiskDao riskDao) {
        this.riskDao = riskDao;
    }

    public RouteRiskResponse analyzeRoutes(GoogleRouteRequest request) throws SQLException {
        List<RouteRiskResponse.RouteRisk> routeRisks = new ArrayList<>();

        if (request == null || request.getRoutes() == null) {
            return new RouteRiskResponse(routeRisks);
        }

        AppConfig cfg = AppConfig.get();
        int maxRoutes = cfg.getInt("safepath.route.max-routes", 5);
        int maxSteps = cfg.getInt("safepath.route.max-steps-per-route", 200);

        List<GoogleRouteRequest.Route> routes = request.getRoutes();
        if (routes.size() > maxRoutes) {
            throw new IllegalArgumentException("Too many routes (max " + maxRoutes + ")");
        }

        int routeIndex = 0;
        for (GoogleRouteRequest.Route route : routes) {
            routeIndex++;
            String routeName = route.getSummary() != null && !route.getSummary().isEmpty()
                ? route.getSummary()
                : "Route " + routeIndex;

            RouteRiskResponse.RouteRisk routeRisk = new RouteRiskResponse.RouteRisk();
            routeRisk.setRouteName(routeName);

            List<RouteRiskResponse.StepRisk> stepRisks = new ArrayList<>();
            double totalMatchedRisk = 0.0;
            int matchedSteps = 0;
            int totalSteps = 0;
            int totalSampled = 0;
            int totalMatchedPoints = 0;
            Map<String, Integer> routeLabelCounts = new HashMap<>();

            if (route.getLegs() != null) {
                for (GoogleRouteRequest.Leg leg : route.getLegs()) {
                    if (leg.getSteps() == null) {
                        continue;
                    }
                    for (GoogleRouteRequest.Step step : leg.getSteps()) {
                        totalSteps++;
                        if (totalSteps > maxSteps) {
                            throw new IllegalArgumentException(
                                "Too many steps on route (max " + maxSteps + ")");
                        }
                        RouteRiskResponse.StepRisk stepRisk = analyzeStep(step);
                        stepRisks.add(stepRisk);
                        totalSampled += stepRisk.getSampledPoints();
                        totalMatchedPoints += stepRisk.getMatchedPoints();

                        if (stepRisk.getMatchedPoints() > 0 && stepRisk.getAverageRiskScore() != null) {
                            totalMatchedRisk += stepRisk.getAverageRiskScore();
                            matchedSteps++;
                            String label = stepRisk.getDominantRiskLabel();
                            routeLabelCounts.merge(label, 1, Integer::sum);
                        }
                    }
                }
            }

            routeRisk.setStepRisks(stepRisks);
            routeRisk.setTotalSteps(totalSteps);
            // Average only over steps that had geographic matches — do not invent 0.0
            routeRisk.setTotalRiskScore(matchedSteps > 0 ? totalMatchedRisk / matchedSteps : null);
            routeRisk.setCoverageRatio(totalSampled == 0 ? 0.0 : (double) totalMatchedPoints / totalSampled);
            routeRisk.setOverallRiskLabel(
                matchedSteps == 0
                    ? "UNKNOWN"
                    : routeLabelCounts.entrySet().stream()
                        .max(Map.Entry.comparingByValue())
                        .map(Map.Entry::getKey)
                        .orElse("UNKNOWN"));

            routeRisks.add(routeRisk);
        }

        return new RouteRiskResponse(routeRisks);
    }

    private RouteRiskResponse.StepRisk analyzeStep(GoogleRouteRequest.Step step) throws SQLException {
        RouteRiskResponse.StepRisk stepRisk = new RouteRiskResponse.StepRisk();
        int maxSamples = AppConfig.get().getInt("safepath.route.max-samples-per-step", 32);

        List<PolylineDecoder.LatLng> points = new ArrayList<>();
        if (step.getPolyline() != null && step.getPolyline().getPoints() != null) {
            String polylineStr = step.getPolyline().getPoints();
            if (!polylineStr.isEmpty() && !"encoded_polyline_string".equals(polylineStr)) {
                try {
                    points = PolylineDecoder.decode(polylineStr);
                } catch (RuntimeException e) {
                    log.warn("Failed to decode polyline: {}", e.getMessage());
                }
            }
        }

        if (points.isEmpty()) {
            if (step.getStartLocation() != null) {
                points.add(new PolylineDecoder.LatLng(
                    step.getStartLocation().getLat(),
                    step.getStartLocation().getLng()));
            }
            if (step.getEndLocation() != null) {
                points.add(new PolylineDecoder.LatLng(
                    step.getEndLocation().getLat(),
                    step.getEndLocation().getLng()));
            }
        }

        List<PolylineDecoder.LatLng> sampled = PolylineDecoder.sample(points, maxSamples);
        stepRisk.setSampledPoints(sampled.size());

        if (sampled.isEmpty()) {
            stepRisk.setAverageRiskScore(null);
            stepRisk.setDominantRiskLabel("UNKNOWN");
            stepRisk.setMatchedPoints(0);
            stepRisk.setCoverageRatio(0.0);
            return stepRisk;
        }

        List<Double> riskScores = new ArrayList<>();
        Map<String, Integer> labelCounts = new HashMap<>();

        for (PolylineDecoder.LatLng p : sampled) {
            StreetSegmentRisk risk = riskDao.findNearestSegment(p.lat, p.lng);
            if (risk != null && risk.getRiskScore() != null) {
                riskScores.add(risk.getRiskScore());
                String label = risk.getRiskLabel() != null ? risk.getRiskLabel() : "UNKNOWN";
                labelCounts.merge(label, 1, Integer::sum);
            }
        }

        stepRisk.setMatchedPoints(riskScores.size());
        stepRisk.setCoverageRatio((double) riskScores.size() / sampled.size());

        if (riskScores.isEmpty()) {
            stepRisk.setAverageRiskScore(null);
            stepRisk.setDominantRiskLabel("UNKNOWN");
        } else {
            stepRisk.setAverageRiskScore(
                riskScores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0));
            stepRisk.setDominantRiskLabel(
                labelCounts.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse("UNKNOWN"));
        }

        return stepRisk;
    }
}
