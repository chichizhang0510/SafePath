package com.safepathjdbc.service;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.StreetSegmentRiskDto;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.web.InputValidators;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Street-segment safety recommendation service.
 */
public class SafetyRecommendationServiceJdbc {

    private final StreetSegmentRiskDao dao;

    public SafetyRecommendationServiceJdbc(StreetSegmentRiskDao dao) {
        this.dao = dao;
    }

    public StreetSegmentRiskDto getRiskBySegment(String unitid) throws SQLException {
        if (unitid == null || unitid.isBlank()) return null;
        StreetSegmentRisk risk = dao.findByUnitidWithStreet(unitid.trim());
        return risk == null ? null : toDto(risk);
    }

    public List<StreetSegmentRiskDto> getRisksByBoundingBox(double west, double south, double east, double north)
        throws SQLException {
        if (!InputValidators.isValidBoundingBox(west, south, east, north)) {
            throw new IllegalArgumentException("Invalid bounding box");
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
