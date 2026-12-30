package com.example.toiletbatch.geocoding;

import com.example.toiletbatch.region.AddressRegionCheck;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** Compare the public record with the same Kakao document, without a reverse-geocoding call. */
final class KoreanAddressMatch {
    private static final Pattern STREET = Pattern.compile(
            "(?:^|\\s)([\\p{L}\\d.·-]+[로길])\\s*(\\d+)(?:-(\\d+))?(?=\\s|[(),]|$)");
    private static final Pattern PAREN_LOCALITY = Pattern.compile("\\(\\s*([가-힣\\d]+(?:동|리|\\d가))(?=\\s|[,\\)])");
    private static final Pattern REGION = Pattern.compile("[가-힣\\d]+(?:[시군구읍면동리]|\\d가)");

    private KoreanAddressMatch() { }

    static boolean matches(String query, String companion, JsonNode document) {
        JsonNode parcel = document.path("address");
        JsonNode road = document.path("road_address");
        String province = province(parcel);
        if (province.isBlank()) return false;
        String district = parcel.path("region_2depth_name").asText("");
        if (district.isBlank() && !"세종특별자치시".equals(province)) return false;
        if (road.isObject() && (!province.equals(province(road))
                || !district.equals(road.path("region_2depth_name").asText("")))) return false;

        var street = STREET.matcher(query);
        if (street.find() && (!street.group(1).equals(road.path("road_name").asText(""))
                || !street.group(2).equals(road.path("main_building_no").asText(""))
                || !(street.group(3) == null ? "" : street.group(3)).equals(road.path("sub_building_no").asText(""))))
            return false;

        // Use legal geography, not the administrative neighbourhood or a building-name substring.
        List<String> names = Arrays.asList((district + " " + parcel.path("region_3depth_name").asText("")).split("\\s+"));
        boolean matched = false;
        for (String address : new String[]{query, companion}) {
            if (address == null || address.isBlank()) continue;
            String[] parts = address.strip().split("[\\s,(]+");
            if (parts.length == 0) continue;
            String first = AddressRegionCheck.canonicalProvince(parts[0]);
            boolean hasProvince = first.endsWith("도") || first.endsWith("특별시") || first.endsWith("광역시")
                    || first.endsWith("특별자치시");
            if (hasProvince && !province.equals(first)) return false;
            if (hasProvince && "세종특별자치시".equals(first)) matched = true;
            for (int i = hasProvince ? 1 : 0; i < parts.length && REGION.matcher(parts[i]).matches(); i++) {
                if (!names.contains(parts[i])) return false;
                matched = true;
            }
            var locality = PAREN_LOCALITY.matcher(address);
            if (locality.find()) {
                if (!names.contains(locality.group(1))) return false;
                matched = true;
            }
        }
        return matched;
    }

    private static String province(JsonNode address) {
        return AddressRegionCheck.canonicalProvince(address.path("region_1depth_name").asText(""));
    }
}
