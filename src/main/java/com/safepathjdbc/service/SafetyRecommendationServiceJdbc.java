package com.safepathjdbc.service;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.StreetSegmentRiskDto;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.CoordinateConverter;
import com.safepathjdbc.util.InputValidator;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC implementation of safety recommendation service for street segments.
 */
public class SafetyRecommendationServiceJdbc {

    private final StreetSegmentRiskDao dao = new StreetSegmentRiskDao();

    public StreetSegmentRiskDto getRiskBySegment(String unitid) throws SQLException {
        if (unitid == null || unitid.isBlank()) return null;
        StreetSegmentRisk risk = dao.findByUnitidWithStreet(unitid);
        return risk == null ? null : toDto(risk);
    }

    public List<StreetSegmentRiskDto> getRisksByBoundingBox(double west, double south, double east, double north) throws SQLException {
        if (east < west || north < south) {
            throw new IllegalArgumentException("Invalid bounding box");
        }
        boolean wgs84 = CoordinateConverter.looksLikeWgs84(west, south)
            && CoordinateConverter.looksLikeWgs84(east, north);
        if (wgs84 && (!InputValidator.isValidLongitude(west) || !InputValidator.isValidLongitude(east)
                || !InputValidator.isValidLatitude(south) || !InputValidator.isValidLatitude(north))) {
            throw new IllegalArgumentException("Bounding box coordinates are out of range");
        }
        List<StreetSegmentRisk> list = dao.findWithinBounds(west, south, east, north);
        List<StreetSegmentRiskDto> out = new ArrayList<>();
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


