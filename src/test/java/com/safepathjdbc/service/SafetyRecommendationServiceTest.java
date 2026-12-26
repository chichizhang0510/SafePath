package com.safepathjdbc.service;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.StreetSegmentRiskDto;
import com.safepathjdbc.model.StreetSegmentRisk;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SafetyRecommendationServiceTest {

    @Mock
    StreetSegmentRiskDao dao;

    @Test
    void invalidBBoxThrows() {
        SafetyRecommendationServiceJdbc svc = new SafetyRecommendationServiceJdbc(dao);
        assertThrows(IllegalArgumentException.class,
            () -> svc.getRisksByBoundingBox(-122.2, 47.6, -122.4, 47.7));
    }

    @Test
    void projectedMetresLookingBBoxThrows() {
        SafetyRecommendationServiceJdbc svc = new SafetyRecommendationServiceJdbc(dao);
        assertThrows(IllegalArgumentException.class,
            () -> svc.getRisksByBoundingBox(1_200_000, 200_000, 1_300_000, 250_000));
    }

    @Test
    void happyPathDelegatesToDao() throws Exception {
        StreetSegmentRisk risk = new StreetSegmentRisk();
        risk.setUnitid("U1");
        risk.setRiskScore(3.5);
        risk.setRiskLabel("LOW");
        risk.setLatitude(47.6);
        risk.setLongitude(-122.3);
        when(dao.findWithinBounds(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
            .thenReturn(List.of(risk));

        SafetyRecommendationServiceJdbc svc = new SafetyRecommendationServiceJdbc(dao);
        List<StreetSegmentRiskDto> out = svc.getRisksByBoundingBox(-122.35, 47.55, -122.25, 47.65);
        assertEquals(1, out.size());
        assertEquals("U1", out.get(0).getUnitid());
        assertEquals(3.5, out.get(0).getRiskScore());
        verify(dao).findWithinBounds(-122.35, 47.55, -122.25, 47.65);
    }
}
