package com.safepathjdbc.service;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.InputValidator;
import com.safepathjdbc.util.PolylineDecoder;
import com.safepathjdbc.util.SpatialSegmentIndex;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Multi-factor, time-aware route risk analysis.
 * Existing response fields stay on a 0-1 scale; additional fields explain
 * the score and recommend Fastest / Safest / Balanced options.
 */
public class RouteRiskServiceJdbc {

    private static final ZoneId SEATTLE = ZoneId.of("America/Los_Angeles");
    private static final double W_DENSITY = 0.45;
    private static final double W_NIGHT = 0.25;
    private static final double W_RECENT = 0.15;
    private static final double W_FRESHNESS = 0.15;

    private final StreetSegmentRiskDao riskDao = new StreetSegmentRiskDao();

    public RouteRiskResponse analyzeRoutes(GoogleRouteRequest request) throws SQLException {
        List<RouteRiskResponse.RouteRisk> routeRisks = new ArrayList<>();
        RouteRiskResponse response = new RouteRiskResponse(routeRisks);
        response.setModelVersion("factors_v1");

        LocalDateTime departure = resolveDeparture(request == null ? null : request.getDepartureTime());
        response.setDepartureTime(departure.atZone(SEATTLE).toOffsetDateTime().toString());

        if (request == null || request.getRoutes() == null) {
            return response;
        }
        if (request.getRoutes().size() > InputValidator.MAX_ROUTE_COUNT) {
            throw new IllegalArgumentException("Too many routes");
        }

        SpatialSegmentIndex.ensureLoaded(riskDao);

        int routeIndex = 0;
        for (GoogleRouteRequest.Route route : request.getRoutes()) {
            routeIndex++;
            routeRisks.add(analyzeRoute(route, routeIndex, departure));
        }

        response.setRecommendations(recommend(routeRisks));
        return response;
    }

    private RouteRiskResponse.RouteRisk analyzeRoute(
            GoogleRouteRequest.Route route, int routeIndex, LocalDateTime departure) throws SQLException {
        String routeName = route.getSummary() != null && !route.getSummary().isEmpty()
            ? route.getSummary()
            : "Route " + routeIndex;

        RouteRiskResponse.RouteRisk routeRisk = new RouteRiskResponse.RouteRisk();
        routeRisk.setRouteName(routeName);

        List<RouteRiskResponse.StepRisk> stepRisks = new ArrayList<>();
        double weightedRisk = 0.0;
        double weightSum = 0.0;
        int matchedPoints = 0;
        int totalPoints = 0;
        int durationSeconds = 0;
        int distanceMeters = 0;
        double densitySum = 0.0;
        double nightSum = 0.0;
        double recentSum = 0.0;
        double freshnessSum = 0.0;
        int factorCount = 0;
        int nightHour = departure.getHour();
        boolean nightTrip = nightHour >= 20 || nightHour < 6;

        if (route.getLegs() != null) {
            for (GoogleRouteRequest.Leg leg : route.getLegs()) {
                if (leg.getDuration() != null) {
                    durationSeconds += Math.max(0, leg.getDuration().getValue());
                }
                if (leg.getDistance() != null) {
                    distanceMeters += Math.max(0, leg.getDistance().getValue());
                }
                if (leg.getSteps() == null) {
                    continue;
                }
                if (leg.getSteps().size() > InputValidator.MAX_STEPS_PER_ROUTE) {
                    throw new IllegalArgumentException("Too many steps in a route");
                }
                for (GoogleRouteRequest.Step step : leg.getSteps()) {
                    StepAnalysis analysis = analyzeStep(step, nightTrip);
                    stepRisks.add(analysis.stepRisk);
                    double stepWeight = step.getDistance() != null && step.getDistance().getValue() > 0
                        ? step.getDistance().getValue()
                        : 1.0;
                    if (analysis.matched > 0) {
                        weightedRisk += analysis.stepRisk.getAverageRiskScore() * stepWeight;
                        weightSum += stepWeight;
                    }
                    matchedPoints += analysis.matched;
                    totalPoints += analysis.sampled;
                    densitySum += analysis.density;
                    nightSum += analysis.night;
                    recentSum += analysis.recent;
                    freshnessSum += analysis.freshness;
                    factorCount += analysis.matched;
                    if (leg.getDuration() == null && step.getDuration() != null) {
                        durationSeconds += Math.max(0, step.getDuration().getValue());
                    }
                    if (leg.getDistance() == null && step.getDistance() != null) {
                        distanceMeters += Math.max(0, step.getDistance().getValue());
                    }
                }
            }
        }

        double coverage = totalPoints == 0 ? 0.0 : (double) matchedPoints / totalPoints;
        double totalRisk = weightSum > 0 ? weightedRisk / weightSum : 0.0;
        routeRisk.setStepRisks(stepRisks);
        routeRisk.setTotalSteps(stepRisks.size());
        routeRisk.setTotalRiskScore(totalRisk);
        routeRisk.setCoverage(coverage);
        routeRisk.setDurationSeconds(durationSeconds);
        routeRisk.setDistanceMeters(distanceMeters);
        boolean insufficient = coverage < 0.30;
        routeRisk.setDataStatus(insufficient ? "INSUFFICIENT_DATA" : "OK");
        routeRisk.setSafetyScore(insufficient
            ? null
            : Math.max(0.0, Math.min(100.0, (1.0 - totalRisk) * 100.0)));
        routeRisk.setFactors(buildFactors(
            factorCount, densitySum, nightSum, recentSum, freshnessSum, nightTrip, coverage));
        return routeRisk;
    }

    private StepAnalysis analyzeStep(GoogleRouteRequest.Step step, boolean nightTrip) throws SQLException {
        RouteRiskResponse.StepRisk stepRisk = new RouteRiskResponse.StepRisk();
        List<PolylineDecoder.LatLng> points = decodePoints(step);

        if (points.size() > InputValidator.MAX_POLYLINE_POINTS) {
            points = points.subList(0, InputValidator.MAX_POLYLINE_POINTS);
        }

        StepAnalysis analysis = new StepAnalysis();
        analysis.sampled = points.size();

        if (points.isEmpty()) {
            stepRisk.setAverageRiskScore(0.0);
            stepRisk.setDominantRiskLabel("UNKNOWN");
            analysis.stepRisk = stepRisk;
            return analysis;
        }

        List<Double> riskScores = new ArrayList<>();
        Map<String, Integer> labelCounts = new HashMap<>();

        for (PolylineDecoder.LatLng p : points) {
            if (!InputValidator.isValidLatitude(p.lat) || !InputValidator.isValidLongitude(p.lng)) {
                continue;
            }
            StreetSegmentRisk risk = riskDao.findNearestSegment(p.lat, p.lng);
            if (risk == null || risk.getRiskScore() == null) {
                continue;
            }
            double score = combineFactors(risk, nightTrip);
            riskScores.add(score);
            String label = risk.getRiskLabel() != null ? risk.getRiskLabel() : "UNKNOWN";
            labelCounts.put(label, labelCounts.getOrDefault(label, 0) + 1);
            analysis.matched++;
            analysis.density += clamp01(risk.getRiskScore());
            analysis.night += risk.getNightFraction() == null ? 0.0 : clamp01(risk.getNightFraction());
            analysis.recent += normalizeRecent(risk.getLast90dIncidents());
            analysis.freshness += freshnessPenalty(risk);
        }

        double avgRisk = riskScores.isEmpty()
            ? 0.0
            : riskScores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        stepRisk.setAverageRiskScore(avgRisk);
        String dominantLabel = labelCounts.entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse(analysis.matched == 0 ? "INSUFFICIENT_DATA" : "UNKNOWN");
        stepRisk.setDominantRiskLabel(dominantLabel);
        analysis.stepRisk = stepRisk;
        return analysis;
    }

    private List<PolylineDecoder.LatLng> decodePoints(GoogleRouteRequest.Step step) {
        List<PolylineDecoder.LatLng> points = new ArrayList<>();
        if (step.getPolyline() != null && step.getPolyline().getPoints() != null) {
            String polylineStr = step.getPolyline().getPoints();
            if (!polylineStr.isEmpty() && !polylineStr.equals("encoded_polyline_string")) {
                try {
                    points = PolylineDecoder.decode(polylineStr);
                } catch (Exception ignored) {
                    points = new ArrayList<>();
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
        return points;
    }

    static double combineFactors(StreetSegmentRisk risk, boolean nightTrip) {
        double density = clamp01(risk.getRiskScore() == null ? 0.0 : risk.getRiskScore());
        double night = risk.getNightFraction() == null ? 0.0 : clamp01(risk.getNightFraction());
        double nightFactor = nightTrip ? night : night * 0.45;
        double recent = normalizeRecent(risk.getLast90dIncidents());
        double freshness = freshnessPenalty(risk);
        return clamp01(W_DENSITY * density + W_NIGHT * nightFactor + W_RECENT * recent + W_FRESHNESS * freshness);
    }

    private static double normalizeRecent(Integer last90) {
        if (last90 == null || last90 <= 0) {
            return 0.0;
        }
        return clamp01(last90 / 20.0);
    }

    private static double freshnessPenalty(StreetSegmentRisk risk) {
        if (risk.getUpdatedAt() == null) {
            return 0.15;
        }
        long days = java.time.Duration.between(risk.getUpdatedAt(), LocalDateTime.now()).toDays();
        if (days <= 7) {
            return 0.0;
        }
        return clamp01(days / 90.0);
    }

    private List<RouteRiskResponse.SafetyFactor> buildFactors(
            int factorCount, double densitySum, double nightSum, double recentSum,
            double freshnessSum, boolean nightTrip, double coverage) {
        List<RouteRiskResponse.SafetyFactor> factors = new ArrayList<>();
        double n = Math.max(1, factorCount);
        factors.add(factor("reported_density", "Reported incident density on nearby street segments",
            100.0 * W_DENSITY * (densitySum / n), 100.0 * W_DENSITY,
            factorCount == 0 ? "No matching street segments" : String.format("Average stored segment score %.2f", densitySum / n),
            "model window from latest risk update", "SPD reports matched to street segments"));
        factors.add(factor("time_of_day", nightTrip ? "Night-time share of nearby reports" : "Daytime adjustment of night-time reports",
            100.0 * W_NIGHT * ((nightTrip ? 1.0 : 0.45) * (nightSum / n)), 100.0 * W_NIGHT,
            String.format("Average night fraction %.0f%%", 100.0 * nightSum / n),
            "hour of offense reports", "SPD reports"));
        factors.add(factor("recent_volume", "Recent reported incident volume",
            100.0 * W_RECENT * (recentSum / n), 100.0 * W_RECENT,
            String.format("Normalized 90-day volume %.2f", recentSum / n),
            "last 90 days", "SPD reports"));
        factors.add(factor("data_freshness", "Age and coverage of the street-segment model",
            100.0 * W_FRESHNESS * (freshnessSum / n) + (coverage < 0.3 ? 10.0 : 0.0), 100.0 * W_FRESHNESS + 10.0,
            String.format("Coverage %.0f%%", coverage * 100.0),
            "latest successful risk update", "street_segment_risk"));
        return factors;
    }

    private static RouteRiskResponse.SafetyFactor factor(
            String key, String label, double points, double maxPoints,
            String evidence, String window, String source) {
        RouteRiskResponse.SafetyFactor f = new RouteRiskResponse.SafetyFactor();
        f.setKey(key);
        f.setLabel(label);
        f.setPoints(round1(points));
        f.setMaxPoints(round1(maxPoints));
        f.setEvidence(evidence);
        f.setWindow(window);
        f.setSource(source);
        return f;
    }

    private Map<String, Integer> recommend(List<RouteRiskResponse.RouteRisk> routes) {
        Map<String, Integer> rec = new LinkedHashMap<>();
        if (routes.isEmpty()) {
            return rec;
        }
        int fastest = 0;
        int safest = 0;
        int balanced = 0;
        int minDuration = Integer.MAX_VALUE;
        double minRisk = Double.MAX_VALUE;
        double minBalanced = Double.MAX_VALUE;
        boolean anyUsable = false;
        for (int i = 0; i < routes.size(); i++) {
            RouteRiskResponse.RouteRisk r = routes.get(i);
            int duration = r.getDurationSeconds() == null || r.getDurationSeconds() <= 0
                ? Integer.MAX_VALUE / 4 : r.getDurationSeconds();
            if (duration < minDuration) {
                minDuration = duration;
                fastest = i;
            }
            boolean usable = !"INSUFFICIENT_DATA".equals(r.getDataStatus());
            if (usable && r.getTotalRiskScore() < minRisk) {
                minRisk = r.getTotalRiskScore();
                safest = i;
                anyUsable = true;
            }
        }
        if (!anyUsable) {
            safest = fastest;
        }
        if (minDuration == Integer.MAX_VALUE) {
            minDuration = 1;
        }
        for (int i = 0; i < routes.size(); i++) {
            RouteRiskResponse.RouteRisk r = routes.get(i);
            boolean usable = !"INSUFFICIENT_DATA".equals(r.getDataStatus());
            if (anyUsable && !usable) {
                continue;
            }
            int duration = r.getDurationSeconds() == null || r.getDurationSeconds() <= 0
                ? minDuration : r.getDurationSeconds();
            double risk = usable ? r.getTotalRiskScore() : 1.0;
            double score = 0.55 * risk + 0.45 * ((duration / (double) minDuration) - 1.0);
            if (score < minBalanced) {
                minBalanced = score;
                balanced = i;
            }
        }
        rec.put("fastest", fastest);
        rec.put("safest", safest);
        rec.put("balanced", balanced);
        return rec;
    }

    private static LocalDateTime resolveDeparture(String raw) {
        if (raw == null || raw.isBlank()) {
            return LocalDateTime.now(SEATTLE);
        }
        try {
            return OffsetDateTime.parse(raw).atZoneSameInstant(SEATTLE).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.parse(raw);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.of(java.time.LocalDate.now(SEATTLE), LocalTime.parse(raw));
        } catch (DateTimeParseException ignored) {
            return LocalDateTime.now(SEATTLE);
        }
    }

    private static double clamp01(double v) {
        if (Double.isNaN(v)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static final class StepAnalysis {
        RouteRiskResponse.StepRisk stepRisk;
        int matched;
        int sampled;
        double density;
        double night;
        double recent;
        double freshness;
    }
}
