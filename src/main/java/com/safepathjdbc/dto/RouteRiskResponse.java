package com.safepathjdbc.dto;

import java.util.List;

/**
 * Route risk analysis result. Includes coverage metadata so clients can
 * distinguish "safe" from "unknown / insufficient data".
 */
public class RouteRiskResponse {

    private List<RouteRisk> routes;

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

    public static class RouteRisk {
        private String routeName;
        /** Null when no geographic matches (UNKNOWN); never coerced to 0.0. */
        private Double totalRiskScore;
        private int totalSteps;
        private double coverageRatio;
        private String overallRiskLabel;
        private List<StepRisk> stepRisks;

        public String getRouteName() {
            return routeName;
        }

        public void setRouteName(String routeName) {
            this.routeName = routeName;
        }

        public Double getTotalRiskScore() {
            return totalRiskScore;
        }

        public void setTotalRiskScore(Double totalRiskScore) {
            this.totalRiskScore = totalRiskScore;
        }

        public int getTotalSteps() {
            return totalSteps;
        }

        public void setTotalSteps(int totalSteps) {
            this.totalSteps = totalSteps;
        }

        public double getCoverageRatio() {
            return coverageRatio;
        }

        public void setCoverageRatio(double coverageRatio) {
            this.coverageRatio = coverageRatio;
        }

        public String getOverallRiskLabel() {
            return overallRiskLabel;
        }

        public void setOverallRiskLabel(String overallRiskLabel) {
            this.overallRiskLabel = overallRiskLabel;
        }

        public List<StepRisk> getStepRisks() {
            return stepRisks;
        }

        public void setStepRisks(List<StepRisk> stepRisks) {
            this.stepRisks = stepRisks;
        }
    }

    public static class StepRisk {
        /** Null when unmatched; never coerced to 0.0. */
        private Double averageRiskScore;
        private String dominantRiskLabel;
        private int sampledPoints;
        private int matchedPoints;
        private double coverageRatio;

        public Double getAverageRiskScore() {
            return averageRiskScore;
        }

        public void setAverageRiskScore(Double averageRiskScore) {
            this.averageRiskScore = averageRiskScore;
        }

        public String getDominantRiskLabel() {
            return dominantRiskLabel;
        }

        public void setDominantRiskLabel(String dominantRiskLabel) {
            this.dominantRiskLabel = dominantRiskLabel;
        }

        public int getSampledPoints() {
            return sampledPoints;
        }

        public void setSampledPoints(int sampledPoints) {
            this.sampledPoints = sampledPoints;
        }

        public int getMatchedPoints() {
            return matchedPoints;
        }

        public void setMatchedPoints(int matchedPoints) {
            this.matchedPoints = matchedPoints;
        }

        public double getCoverageRatio() {
            return coverageRatio;
        }

        public void setCoverageRatio(double coverageRatio) {
            this.coverageRatio = coverageRatio;
        }
    }
}
