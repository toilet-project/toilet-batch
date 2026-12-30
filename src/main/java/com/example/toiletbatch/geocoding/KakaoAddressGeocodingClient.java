package com.example.toiletbatch.geocoding;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class KakaoAddressGeocodingClient {

    private final RestClient restClient;
    private final KakaoGeocodingProperties properties;
    private final ObjectMapper objectMapper;

    public KakaoAddressGeocodingClient(
            RestClient.Builder restClientBuilder,
            KakaoGeocodingProperties properties,
            ObjectMapper objectMapper
    ) {
        this.restClient = restClientBuilder.build();
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** Only an explicit zero-result response allows a second search with the parcel address. */
    public record Lookup(Optional<Coordinate> coordinate, boolean noResults) {
        public static final Lookup EMPTY = new Lookup(Optional.empty(), true);
        public static final Lookup REJECTED = new Lookup(Optional.empty(), false);
    }

    /** Normalization must not silently pick the first of several address candidates. */
    public Optional<Coordinate> geocodeUnique(String address) {
        return lookupUnique(address, null).coordinate();
    }

    public Lookup lookupUnique(String address, String companionAddress) {
        if (!StringUtils.hasText(properties.restApiKey())) {
            throw new IllegalStateException("KAKAO_REST_API_KEY 환경 변수가 설정되지 않았습니다.");
        }

        URI uri = UriComponentsBuilder.fromUriString(properties.baseUrl())
                .path("/v2/local/search/address.json")
                .queryParam("query", address)
                .build()
                .encode()
                .toUri();

        String response = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + properties.restApiKey())
                .retrieve()
                .body(String.class);

        return parseUnique(response, address, companionAddress);
    }

    Lookup parseUnique(String response, String address, String companionAddress) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode documents = root.path("documents");
            JsonNode total = root.path("meta").path("total_count");
            if (!documents.isArray() || !total.isIntegralNumber() || !total.canConvertToInt()) return Lookup.REJECTED;
            if (total.intValue() == 0 && documents.isEmpty()) return Lookup.EMPTY;
            if (total.intValue() != 1 || documents.size() != 1) return Lookup.REJECTED;
            JsonNode document = documents.get(0);
            if (!KoreanAddressMatch.matches(address, companionAddress, document)) return Lookup.REJECTED;
            BigDecimal latitude = new BigDecimal(document.path("y").asText());
            BigDecimal longitude = new BigDecimal(document.path("x").asText());
            // Public restroom coordinates must be in Korea, even when the response claims a matching name.
            if (latitude.compareTo(BigDecimal.valueOf(33)) < 0 || latitude.compareTo(BigDecimal.valueOf(39)) > 0
                    || longitude.compareTo(BigDecimal.valueOf(124)) < 0 || longitude.compareTo(BigDecimal.valueOf(132)) > 0)
                return Lookup.REJECTED;
            return new Lookup(Optional.of(new Coordinate(latitude, longitude)), false);
        } catch (JsonProcessingException | NumberFormatException exception) {
            throw new IllegalStateException("카카오 주소 지오코딩 응답을 해석하지 못했습니다.", exception);
        }
    }
}
