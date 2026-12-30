package com.example.toiletbatch.geocoding;

import java.math.BigDecimal;

public record Coordinate(BigDecimal latitude, BigDecimal longitude) {
    /** A withdrawn pin must stay absent until an operator resolves the location. */
    public static boolean protectedSource(String source) {
        return "ADMIN_CONFIRMED".equals(source) || "COORDINATE_REVIEW".equals(source);
    }
}
