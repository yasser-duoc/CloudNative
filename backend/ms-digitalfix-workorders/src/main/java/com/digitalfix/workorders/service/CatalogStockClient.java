package com.digitalfix.workorders.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CatalogStockClient {

    private final RestClient restClient;

    public CatalogStockClient(RestClient.Builder builder,
                              @Value("${CATALOG_SERVICE_URL:http://localhost:8082}") String catalogServiceUrl) {
        this.restClient = builder.baseUrl(catalogServiceUrl).build();
    }

    public void consume(Long sparePartId, Integer quantity, String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "An access token is required to consume catalog stock");
        }
        try {
            restClient.patch()
                    .uri("/api/catalog/spareparts/{id}/consume", sparePartId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .body(new StockConsumptionRequest(quantity))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(ex.getStatusCode(),
                    "Catalog stock consumption failed: " + ex.getStatusText());
        } catch (ResourceAccessException ex) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "Catalog is unavailable; the work order was not assigned", ex);
        }
    }

    private record StockConsumptionRequest(Integer quantity) {
    }
}
