package com.safepathjdbc.model;

import java.time.LocalDateTime;

/**
 * Segment risk model used by JDBC services.
 * Contains both risk fields and basic street location info for map display.
 */
public class StreetSegmentRisk {

    private String unitid;
    private Double riskScore;
    private String riskLabel;

    private Integer clusterId;
    private Double incidentDensity;
    private Double nightFraction;
    private Integer last90dIncidents;
    private String modelVersion;
    private String overrideReason;
    private LocalDateTime updatedAt;

    private String streetName;
    private Double latitude;
    private Double longitude;
    private Double statePlaneX;
    private Double statePlaneY;

    public String getUnitid() {
        return unitid;
    }

    public void setUnitid(String unitid) {
        this.unitid = unitid;
    }

    public Double getRiskScore() {
        return riskScore;
    }

    public void setRiskScore(Double riskScore) {
        this.riskScore = riskScore;
    }

    public String getRiskLabel() {
        return riskLabel;
    }

    public void setRiskLabel(String riskLabel) {
        this.riskLabel = riskLabel;
    }

    public Integer getClusterId() {
        return clusterId;
    }

    public void setClusterId(Integer clusterId) {
        this.clusterId = clusterId;
    }

    public Double getIncidentDensity() {
        return incidentDensity;
    }

    public void setIncidentDensity(Double incidentDensity) {
        this.incidentDensity = incidentDensity;
    }

    public Double getNightFraction() {
        return nightFraction;
    }

    public void setNightFraction(Double nightFraction) {
        this.nightFraction = nightFraction;
    }

    public Integer getLast90dIncidents() {
        return last90dIncidents;
    }

    public void setLast90dIncidents(Integer last90dIncidents) {
        this.last90dIncidents = last90dIncidents;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public void setModelVersion(String modelVersion) {
        this.modelVersion = modelVersion;
    }

    public String getOverrideReason() {
        return overrideReason;
    }

    public void setOverrideReason(String overrideReason) {
        this.overrideReason = overrideReason;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getStreetName() {
        return streetName;
    }

    public void setStreetName(String streetName) {
        this.streetName = streetName;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Double getStatePlaneX() {
        return statePlaneX;
    }

    public void setStatePlaneX(Double statePlaneX) {
        this.statePlaneX = statePlaneX;
    }

    public Double getStatePlaneY() {
        return statePlaneY;
    }

    public void setStatePlaneY(Double statePlaneY) {
        this.statePlaneY = statePlaneY;
    }
}
