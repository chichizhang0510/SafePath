package com.safepathjdbc.service;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.StreetSegmentRiskDto;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.CoordinateConverter;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Street-segment safety lookups. Bounding boxes are WGS84.
 */
public class SafetyRecommendationServiceJdbc {

    private final StreetSegmentRiskDao dao;

    public SafetyRecommendationServiceJdbc() {
        this(new StreetSegmentRiskDao());
    }

    public SafetyRecommendationServiceJdbc(StreetSegmentRiskDao dao) {
        this.dao = dao;
    }

    public StreetSegmentRiskDto getRiskBySegment(String unitid) throws SQLException {
        if (unitid == null || unitid.isBlank()) {
            return null;
        }
        StreetSegmentRisk risk = dao.findByUnitidWithStreet(unitid.trim());
        return risk == null ? null : toDto(risk);
    }

    public List<StreetSegmentRiskDto> getRisksByBoundingBox(double west, double south, double east, double north)
        throws SQLException {
        if (east < west || north < south) {
            throw new IllegalArgumentException("Invalid bounding box: east < west or north < south");
        }
        if (!CoordinateConverter.isPlausibleWgs84(south, west) || !CoordinateConverter.isPlausibleWgs84(north, east)) {
            throw new IllegalArgumentException("Bounding box coordinates must be WGS84 lat/lng");
        }
        // Guard against callers accidentally passing State Plane metres
        if (Math.abs(west) > 180 || Math.abs(east) > 180 || Math.abs(south) > 90 || Math.abs(north) > 90) {
            throw new IllegalArgumentException("Bounding box looks like projected metres; pass WGS84 degrees");
        }

        List<StreetSegmentRisk> list = dao.findWithinBounds(west, south, east, north);
        List<StreetSegmentRiskDto> out = new ArrayList<>(list.size());
        for (StreetSegmentRisk r : list) {
            out.add(toDto(r));
        }
        return out;
    }

    private StreetSegmentRiskDto toDto(StreetSegmentRisk risk) {
        StreetSegmentRiskDto dto = new StreetSegmentRiskDto();
        dto.setUnitid(risk.getUnitid());
        dto.setRiskLabel(risk.getRiskLabel());
        dto.setRiskScore(risk.getRiskScore());
        dto.setClusterId(risk.getClusterId());
        dto.setIncidentDensity(risk.getIncidentDensity());
        dto.setNightFraction(risk.getNightFraction());
        dto.setLast90dIncidents(risk.getLast90dIncidents());
        dto.setModelVersion(risk.getModelVersion());
        dto.setOverrideReason(risk.getOverrideReason());
        dto.setStreetName(risk.getStreetName());
        dto.setLatitude(risk.getLatitude());
        dto.setLongitude(risk.getLongitude());
        return dto;
    }
}
