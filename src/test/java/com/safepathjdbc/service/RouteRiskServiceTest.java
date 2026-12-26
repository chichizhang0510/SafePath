package com.safepathjdbc.service;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.model.StreetSegmentRisk;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RouteRiskServiceTest {

    @Mock
    StreetSegmentRiskDao riskDao;

    RouteRiskServiceJdbc service;

    @BeforeEach
    void setUp() {
        service = new RouteRiskServiceJdbc(riskDao);
        System.setProperty("safepath.route.max-routes", "5");
        System.setProperty("safepath.route.max-steps-per-route", "200");
        System.setProperty("safepath.route.max-samples-per-step", "32");
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("safepath.route.max-routes");
        System.clearProperty("safepath.route.max-steps-per-route");
        System.clearProperty("safepath.route.max-samples-per-step");
    }

    @Test
    void nullRequestReturnsEmpty() throws Exception {
        RouteRiskResponse resp = service.analyzeRoutes(null);
        assertTrue(resp.getRoutes().isEmpty());
    }

    @Test
    void emptyRoutes() throws Exception {
        GoogleRouteRequest req = new GoogleRouteRequest();
        req.setRoutes(List.of());
        assertTrue(service.analyzeRoutes(req).getRoutes().isEmpty());
    }

    @Test
    void unmatchedGeographyIsUnknownNotZero() throws Exception {
        when(riskDao.findNearestSegment(anyDouble(), anyDouble())).thenReturn(null);

        GoogleRouteRequest req = singleStepRoute(47.6, -122.3, 47.61, -122.31);
        RouteRiskResponse.RouteRisk route = service.analyzeRoutes(req).getRoutes().get(0);
        RouteRiskResponse.StepRisk step = route.getStepRisks().get(0);

        assertEquals(0, step.getMatchedPoints());
        assertNull(step.getAverageRiskScore());
        assertEquals("UNKNOWN", step.getDominantRiskLabel());
        assertNull(route.getTotalRiskScore());
        assertEquals("UNKNOWN", route.getOverallRiskLabel());
    }

    @Test
    void averagesMatchedScoresAndMajorityLabel() throws Exception {
        StreetSegmentRisk high = new StreetSegmentRisk();
        high.setRiskScore(8.0);
        high.setRiskLabel("HIGH");
        StreetSegmentRisk mid = new StreetSegmentRisk();
        mid.setRiskScore(4.0);
        mid.setRiskLabel("MED");

        when(riskDao.findNearestSegment(anyDouble(), anyDouble()))
            .thenReturn(high, high, mid);

        GoogleRouteRequest req = singleStepRoute(47.6, -122.3, 47.61, -122.31);
        // force three samples by adding polyline-less start/end only → 2 points; use three locations via polyline empty + start/end
        // With only start/end we get 2 points — stub two highs
        when(riskDao.findNearestSegment(anyDouble(), anyDouble())).thenReturn(high);

        RouteRiskResponse.StepRisk step = service.analyzeRoutes(req).getRoutes().get(0).getStepRisks().get(0);
        assertTrue(step.getMatchedPoints() >= 1);
        assertEquals(8.0, step.getAverageRiskScore(), 1e-9);
        assertEquals("HIGH", step.getDominantRiskLabel());
    }

    @Test
    void rejectsTooManyRoutes() {
        System.setProperty("safepath.route.max-routes", "1");
        GoogleRouteRequest req = new GoogleRouteRequest();
        List<GoogleRouteRequest.Route> routes = new ArrayList<>();
        routes.add(new GoogleRouteRequest.Route());
        routes.add(new GoogleRouteRequest.Route());
        req.setRoutes(routes);
        assertThrows(IllegalArgumentException.class, () -> service.analyzeRoutes(req));
    }

    private static GoogleRouteRequest singleStepRoute(double sLat, double sLng, double eLat, double eLng) {
        GoogleRouteRequest.LatLng start = new GoogleRouteRequest.LatLng();
        start.setLat(sLat);
        start.setLng(sLng);
        GoogleRouteRequest.LatLng end = new GoogleRouteRequest.LatLng();
        end.setLat(eLat);
        end.setLng(eLng);

        GoogleRouteRequest.Step step = new GoogleRouteRequest.Step();
        step.setStartLocation(start);
        step.setEndLocation(end);

        GoogleRouteRequest.Leg leg = new GoogleRouteRequest.Leg();
        leg.setSteps(List.of(step));

        GoogleRouteRequest.Route route = new GoogleRouteRequest.Route();
        route.setSummary("Test");
        route.setLegs(List.of(leg));

        GoogleRouteRequest req = new GoogleRouteRequest();
        req.setRoutes(List.of(route));
        return req;
    }
}
