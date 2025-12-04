package com.safepathjdbc.util;

import java.util.ArrayList;
import java.util.List;

/**
 * 从 Spring Boot 版本复制过来的 Polyline 解码工具，
 * 用于把 Google Directions 的 polyline 字符串解码成经纬度点。
 */
public class PolylineDecoder {

    public static class LatLng {
        public final double lat;
        public final double lng;

        public LatLng(double lat, double lng) {
            this.lat = lat;
            this.lng = lng;
        }
    }

    /**
     * 解码 Google polyline 字符串。
     * 如果解码失败或字符串无效，返回空列表。
     */
    public static List<LatLng> decode(String encodedPath) {
        List<LatLng> path = new ArrayList<>();
        
        if (encodedPath == null || encodedPath.isEmpty()) {
            return path;
        }
        
        try {
            int index = 0;
            int len = encodedPath.length();
            int lat = 0, lng = 0;

            while (index < len) {
                int result = 1;
                int shift = 0;
                int b;
                do {
                    if (index >= len) {
                        // Invalid encoded string - return what we have so far
                        return path;
                    }
                    b = encodedPath.charAt(index++) - 63 - 1;
                    result += b << shift;
                    shift += 5;
                } while (b >= 0x1f && index < len);
                lat += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);

                result = 1;
                shift = 0;
                do {
                    if (index >= len) {
                        // Invalid encoded string - return what we have so far
                        return path;
                    }
                    b = encodedPath.charAt(index++) - 63 - 1;
                    result += b << shift;
                    shift += 5;
                } while (b >= 0x1f && index < len);
                lng += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);

                path.add(new LatLng(lat * 1e-5, lng * 1e-5));
            }
        } catch (Exception e) {
            // If any error occurs during decoding, return empty list
            // The caller will fall back to using start/end locations
            return new ArrayList<>();
        }
        
        return path;
    }
}


