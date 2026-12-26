package com.safepathjdbc.service;

import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.CoordinateConverter;
import com.safepathjdbc.util.SpatialSegmentIndex;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteRiskScoringTest {

    @AfterEach
    void tearDown() {
        SpatialSegmentIndex.invalidate();
    }

    @Test
    void nightTripScoresHigherWhenNightFractionIsHigh() {
        StreetSegmentRisk risk = baseRisk();
        risk.setNightFraction(0.9);
        double day = RouteRiskServiceJdbc.combineFactors(risk, false);
        double night = RouteRiskServiceJdbc.combineFactors(risk, true);
        assertTrue(night > day);
    }

    @Test
    void unmatchedRouteIsInsufficientDataNotSafe() throws Exception {
        SpatialSegmentIndex.replace(List.of());
        GoogleRouteRequest request = requestAt(40.0, -74.0, 40.01, -74.01);
        RouteRiskResponse response = new RouteRiskServiceJdbc().analyzeRoutes(request);
        assertEquals(1, response.getRoutes().size());
        assertEquals("INSUFFICIENT_DATA", response.getRoutes().get(0).getDataStatus());
        assertEquals(null, response.getRoutes().get(0).getSafetyScore());
        assertNotNull(response.getRecommendations());
    }

    @Test
    void matchedRouteKeepsLegacyFieldsAndAddsExplanations() throws Exception {
        SpatialSegmentIndex.replace(List.of(segment("SEG1", 47.6062, -122.3321, 0.4, 0.3, 4)));
        GoogleRouteRequest request = requestAt(47.6062, -122.3321, 47.6063, -122.3320);
        request.setDepartureTime("2026-12-26T22:00:00-08:00");

        RouteRiskResponse response = new RouteRiskServiceJdbc().analyzeRoutes(request);
        RouteRiskResponse.RouteRisk route = response.getRoutes().get(0);
        assertEquals("OK", route.getDataStatus());
        assertTrue(route.getTotalRiskScore() >= 0.0 && route.getTotalRiskScore() <= 1.0);
        assertNotNull(route.getStepRisks());
        assertFalse(route.getStepRisks().isEmpty());
        assertNotNull(route.getFactors());
        assertEquals(4, route.getFactors().size());
        assertEquals("factors_v1", response.getModelVersion());
        assertTrue(response.getRecommendations().containsKey("safest"));
        assertTrue(response.getRecommendations().containsKey("fastest"));
        assertTrue(response.getRecommendations().containsKey("balanced"));
    }

    @Test
    void recommendationsSkipInsufficientRoutesWhenAScoredRouteExists() throws Exception {
        SpatialSegmentIndex.replace(List.of(segment("SEG1", 47.6062, -122.3321, 0.4, 0.3, 4)));
        GoogleRouteRequest scored = requestAt(47.6062, -122.3321, 47.6063, -122.3320);
        GoogleRouteRequest unmatched = requestAt(40.0, -74.0, 40.01, -74.01);
        unmatched.getRoutes().get(0).getLegs().get(0).getDuration().setValue(60);
        scored.getRoutes().get(0).setSummary("Scored");
        unmatched.getRoutes().get(0).setSummary("Unmatched");
        scored.setRoutes(new java.util.ArrayList<>(scored.getRoutes()));
        scored.getRoutes().add(unmatched.getRoutes().get(0));

        RouteRiskResponse response = new RouteRiskServiceJdbc().analyzeRoutes(scored);
        assertEquals("OK", response.getRoutes().get(0).getDataStatus());
        assertEquals("INSUFFICIENT_DATA", response.getRoutes().get(1).getDataStatus());
        assertEquals(1, response.getRecommendations().get("fastest"));
        assertEquals(0, response.getRecommendations().get("safest"));
        assertEquals(0, response.getRecommendations().get("balanced"));
    }

    private static StreetSegmentRisk baseRisk() {
        StreetSegmentRisk risk = new StreetSegmentRisk();
        risk.setRiskScore(0.4);
        risk.setNightFraction(0.2);
        risk.setLast90dIncidents(3);
        risk.setUpdatedAt(LocalDateTime.now());
        return risk;
    }

    private static StreetSegmentRisk segment(String id, double lat, double lon, double score, double night, int last90) {
        StreetSegmentRisk r = baseRisk();
        r.setUnitid(id);
        r.setRiskScore(score);
        r.setNightFraction(night);
        r.setLast90dIncidents(last90);
        r.setRiskLabel("MEDIUM");
        double[] plane = CoordinateConverter.wgs84ToStatePlane(lat, lon);
        r.setStatePlaneX(plane[0]);
        r.setStatePlaneY(plane[1]);
        r.setLatitude(lat);
        r.setLongitude(lon);
        return r;
    }

    private static GoogleRouteRequest requestAt(double lat1, double lon1, double lat2, double lon2) {
        GoogleRouteRequest req = new GoogleRouteRequest();
        GoogleRouteRequest.Route route = new GoogleRouteRequest.Route();
        route.setSummary("Test");
        GoogleRouteRequest.Leg leg = new GoogleRouteRequest.Leg();
        GoogleRouteRequest.Distance distance = new GoogleRouteRequest.Distance();
        distance.setValue(400);
        GoogleRouteRequest.Duration duration = new GoogleRouteRequest.Duration();
        duration.setValue(180);
        leg.setDistance(distance);
        leg.setDuration(duration);
        GoogleRouteRequest.Step step = new GoogleRouteRequest.Step();
        GoogleRouteRequest.LatLng start = new GoogleRouteRequest.LatLng();
        start.setLat(lat1);
        start.setLng(lon1);
        GoogleRouteRequest.LatLng end = new GoogleRouteRequest.LatLng();
        end.setLat(lat2);
        end.setLng(lon2);
        step.setStartLocation(start);
        step.setEndLocation(end);
        step.setDistance(distance);
        step.setDuration(duration);
        leg.setSteps(List.of(step));
        route.setLegs(List.of(leg));
        req.setRoutes(List.of(route));
        return req;
    }
}
