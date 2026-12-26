package com.safepathjdbc.service;

import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.geo.SegmentPoint;
import com.safepathjdbc.geo.SegmentRiskLookup;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteRiskServiceJdbcTest {

    private final SegmentRiskLookup fixedLookup = (lat, lng) ->
        Optional.of(new SegmentPoint("SEG1", 0, 0, 6.0, "HIGH"));

    @Test
    void nullRequestReturnsEmptyRoutes() {
        RouteRiskServiceJdbc service = new RouteRiskServiceJdbc(fixedLookup);
        RouteRiskResponse resp = service.analyzeRoutes(null);
        assertTrue(resp.getRoutes().isEmpty());
    }

    @Test
    void aggregatesStepRiskFromStartEndFallback() {
        RouteRiskServiceJdbc service = new RouteRiskServiceJdbc(fixedLookup);

        GoogleRouteRequest.Step step = new GoogleRouteRequest.Step();
        GoogleRouteRequest.LatLng start = new GoogleRouteRequest.LatLng();
        start.setLat(47.61);
        start.setLng(-122.33);
        GoogleRouteRequest.LatLng end = new GoogleRouteRequest.LatLng();
        end.setLat(47.62);
        end.setLng(-122.34);
        step.setStartLocation(start);
        step.setEndLocation(end);

        GoogleRouteRequest.Leg leg = new GoogleRouteRequest.Leg();
        leg.setSteps(List.of(step));
        GoogleRouteRequest.Route route = new GoogleRouteRequest.Route();
        route.setSummary("Test Route");
        route.setLegs(List.of(leg));
        GoogleRouteRequest request = new GoogleRouteRequest();
        request.setRoutes(List.of(route));

        RouteRiskResponse resp = service.analyzeRoutes(request);
        assertEquals(1, resp.getRoutes().size());
        RouteRiskResponse.RouteRisk rr = resp.getRoutes().get(0);
        assertEquals("Test Route", rr.getRouteName());
        assertEquals(1, rr.getTotalSteps());
        assertEquals(6.0, rr.getTotalRiskScore(), 1e-9);
        assertEquals("HIGH", rr.getStepRisks().get(0).getDominantRiskLabel());
    }

    @Test
    void missingLookupYieldsZeroUnknown() {
        RouteRiskServiceJdbc service = new RouteRiskServiceJdbc((lat, lng) -> Optional.empty());

        GoogleRouteRequest.Step step = new GoogleRouteRequest.Step();
        GoogleRouteRequest.LatLng start = new GoogleRouteRequest.LatLng();
        start.setLat(47.6);
        start.setLng(-122.3);
        step.setStartLocation(start);

        GoogleRouteRequest.Leg leg = new GoogleRouteRequest.Leg();
        leg.setSteps(List.of(step));
        GoogleRouteRequest.Route route = new GoogleRouteRequest.Route();
        route.setLegs(List.of(leg));
        GoogleRouteRequest request = new GoogleRouteRequest();
        request.setRoutes(List.of(route));

        RouteRiskResponse.RouteRisk rr = service.analyzeRoutes(request).getRoutes().get(0);
        assertEquals(0.0, rr.getTotalRiskScore(), 1e-9);
        assertEquals("UNKNOWN", rr.getStepRisks().get(0).getDominantRiskLabel());
    }

    @Test
    void downsampleCapsPointCount() {
        List<com.safepathjdbc.geo.LatLng> many = new java.util.ArrayList<>();
        for (int i = 0; i < 200; i++) {
            many.add(new com.safepathjdbc.geo.LatLng(47.0 + i * 0.0001, -122.0));
        }
        List<com.safepathjdbc.geo.LatLng> out = RouteRiskServiceJdbc.downsample(many, 64);
        assertEquals(64, out.size());
        assertEquals(many.get(0), out.get(0));
        assertEquals(many.get(many.size() - 1), out.get(out.size() - 1));
    }
}
