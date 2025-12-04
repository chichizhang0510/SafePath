package com.safepathjdbc.dto;

import java.util.List;

/**
 * route risk analysis result DTO, structure is consistent with the Spring Boot version,
 * to facilitate frontend reuse of the same parsing logic.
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

    /**
     * the overall risk information of a single route.
     */
    public static class RouteRisk {
        private String routeName;
        private double totalRiskScore;
        private int totalSteps;
        private List<StepRisk> stepRisks;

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
    }

    /**
     * the risk information of a single step.
     */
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
}


