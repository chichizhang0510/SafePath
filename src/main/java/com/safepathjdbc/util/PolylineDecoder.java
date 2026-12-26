package com.safepathjdbc.util;

import java.util.ArrayList;
import java.util.List;

/**
 * @deprecated Prefer {@link com.safepathjdbc.geo.PolylineDecoder}.
 */
@Deprecated
public final class PolylineDecoder {

    public static class LatLng {
        public final double lat;
        public final double lng;

        public LatLng(double lat, double lng) {
            this.lat = lat;
            this.lng = lng;
        }
    }

    private PolylineDecoder() {}

    public static List<LatLng> decode(String encodedPath) {
        List<com.safepathjdbc.geo.LatLng> decoded = com.safepathjdbc.geo.PolylineDecoder.decode(encodedPath);
        List<LatLng> out = new ArrayList<>(decoded.size());
        for (com.safepathjdbc.geo.LatLng p : decoded) {
            out.add(new LatLng(p.lat(), p.lng()));
        }
        return out;
    }
}
