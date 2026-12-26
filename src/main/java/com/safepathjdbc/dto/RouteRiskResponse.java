package com.safepathjdbc.dto;

import java.util.List;
import java.util.Map;

/**
 * Route risk analysis result. Existing fields stay in place; additional
 * fields explain the score and recommend Fastest / Safest / Balanced routes.
 */
public class RouteRiskResponse {

    private List<RouteRisk> routes;
    private String modelVersion;
    private String departureTime;
    private Map<String, Integer> recommendations;

    public RouteRiskResponse() {
    }

    public RouteRiskResponse(List<RouteRisk> routes) {
        this.routes = routes;
    }

    public List<RouteRisk> getRoutes() {
        return routes;
    }

    public void setRoutes(List<RouteRisk> routes) {
        this.routes = routes;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public void setModelVersion(String modelVersion) {
        this.modelVersion = modelVersion;
    }

    public String getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(String departureTime) {
        this.departureTime = departureTime;
    }

    public Map<String, Integer> getRecommendations() {
        return recommendations;
    }

    public void setRecommendations(Map<String, Integer> recommendations) {
        this.recommendations = recommendations;
    }

    public static class RouteRisk {
        private String routeName;
        private double totalRiskScore;
        private int totalSteps;
        private List<StepRisk> stepRisks;
        private Double safetyScore;
        private Double coverage;
        private String dataStatus;
        private Integer durationSeconds;
        private Integer distanceMeters;
        private List<SafetyFactor> factors;

        public String getRouteName() {
            return routeName;
        }

        public void setRouteName(String routeName) {
            this.routeName = routeName;
        }

        public double getTotalRiskScore() {
            return totalRiskScore;
        }

        public void setTotalRiskScore(double totalRiskScore) {
            this.totalRiskScore = totalRiskScore;
        }

        public int getTotalSteps() {
            return totalSteps;
        }

        public void setTotalSteps(int totalSteps) {
            this.totalSteps = totalSteps;
        }

        public List<StepRisk> getStepRisks() {
            return stepRisks;
        }

        public void setStepRisks(List<StepRisk> stepRisks) {
            this.stepRisks = stepRisks;
        }

        public Double getSafetyScore() {
            return safetyScore;
        }

        public void setSafetyScore(Double safetyScore) {
            this.safetyScore = safetyScore;
        }

        public Double getCoverage() {
            return coverage;
        }

        public void setCoverage(Double coverage) {
            this.coverage = coverage;
        }

        public String getDataStatus() {
            return dataStatus;
        }

        public void setDataStatus(String dataStatus) {
            this.dataStatus = dataStatus;
        }

        public Integer getDurationSeconds() {
            return durationSeconds;
        }

        public void setDurationSeconds(Integer durationSeconds) {
            this.durationSeconds = durationSeconds;
        }

        public Integer getDistanceMeters() {
            return distanceMeters;
        }

        public void setDistanceMeters(Integer distanceMeters) {
            this.distanceMeters = distanceMeters;
        }

        public List<SafetyFactor> getFactors() {
            return factors;
        }

        public void setFactors(List<SafetyFactor> factors) {
            this.factors = factors;
        }
    }

    public static class StepRisk {
        private double averageRiskScore;
        private String dominantRiskLabel;

        public double getAverageRiskScore() {
            return averageRiskScore;
        }

        public void setAverageRiskScore(double averageRiskScore) {
            this.averageRiskScore = averageRiskScore;
        }

        public String getDominantRiskLabel() {
            return dominantRiskLabel;
        }

        public void setDominantRiskLabel(String dominantRiskLabel) {
            this.dominantRiskLabel = dominantRiskLabel;
        }
    }

    public static class SafetyFactor {
        private String key;
        private String label;
        private double points;
        private double maxPoints;
        private String evidence;
        private String window;
        private String source;

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public double getPoints() {
            return points;
        }

        public void setPoints(double points) {
            this.points = points;
        }

        public double getMaxPoints() {
            return maxPoints;
        }

        public void setMaxPoints(double maxPoints) {
            this.maxPoints = maxPoints;
        }

        public String getEvidence() {
            return evidence;
        }

        public void setEvidence(String evidence) {
            this.evidence = evidence;
        }

        public String getWindow() {
            return window;
        }

        public void setWindow(String window) {
            this.window = window;
        }

        public String getSource() {
            return source;
        }

        public void setSource(String source) {
            this.source = source;
        }
    }
}
