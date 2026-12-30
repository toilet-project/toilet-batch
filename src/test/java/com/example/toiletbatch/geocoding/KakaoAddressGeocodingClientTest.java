package com.example.toiletbatch.geocoding;

import com.example.toiletbatch.geocoding.KakaoAddressGeocodingClient.Lookup;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KakaoAddressGeocodingClientTest {
    private final KakaoAddressGeocodingClient client = new KakaoAddressGeocodingClient(
            RestClient.builder(), new KakaoGeocodingProperties("https://example.invalid", "test"), new ObjectMapper());
    private static final String ROAD = "중앙로 197 (금남로4가)";
    private static final String DOCUMENT = """
            {"x":"126.9892304","y":"37.7934079",
             "address":{"region_1depth_name":"경기","region_2depth_name":"양주시","region_3depth_name":"백석읍 오산리"},
             "road_address":{"region_1depth_name":"경기도","region_2depth_name":"양주시","road_name":"중앙로",
                             "main_building_no":"197","sub_building_no":""}}
            """;
    private static final String RESPONSE = "{\"meta\":{\"total_count\":1},\"documents\":[" + DOCUMENT + "]}";

    @Test void rejectsSingleCandidateInWrongLocalityEvenWithoutProvince() {
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, ROAD, null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "중앙로 197 (금남로4가, 원각사)", null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "동구 중앙로 197", null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "중앙로 197", null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "경기 양주시 중앙로 197", "광주 동구 금남로4가 51"));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "경기 양주시 중앙로 197", "경기 양주시 백석읍 다른리 1"));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "경기 양주시 중앙로 197-1", null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "경기 양주시 중앙로 198", null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE, "서울특별시 양주시 중앙로 197", null));
    }

    @Test void requiresExactlyOneTotalAndOneDocument() {
        String road = "경기 양주시 중앙로 197";
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE.replace("count\":1", "count\":26"), road, null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE.replace(DOCUMENT, DOCUMENT + "," + DOCUMENT), road, null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE.replace("total_count", "other"), road, null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE.replace("37.7934079", "0"), road, null));
        assertEquals(Lookup.REJECTED, client.parseUnique(RESPONSE.replace("경기도", "광주"), road, null));
        assertEquals(Lookup.EMPTY, client.parseUnique("{\"meta\":{\"total_count\":0},\"documents\":[]}", road, null));
    }

    @Test void acceptsMatchingAliasesParcelAndLegalLocality() {
        Coordinate point = new Coordinate(new BigDecimal("37.7934079"), new BigDecimal("126.9892304"));
        assertEquals(point, client.parseUnique(RESPONSE, "경기도 양주시 백석읍 중앙로 197 (오산리)", "오산리 543-9").coordinate().orElseThrow());
        assertEquals(point, client.parseUnique(RESPONSE, "경기 양주시 중앙로 197", null).coordinate().orElseThrow());
        assertEquals(point, client.parseUnique(RESPONSE, "양주시 백석읍 오산리 543-9", null).coordinate().orElseThrow());
    }
}
