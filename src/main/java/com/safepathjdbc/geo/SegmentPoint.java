package com.safepathjdbc.geo;

/**
 * A street-segment midpoint in State Plane space with risk attributes.
 */
public record SegmentPoint(
    String unitid,
    double statePlaneX,
    double statePlaneY,
    Double riskScore,
    String riskLabel
) {}
