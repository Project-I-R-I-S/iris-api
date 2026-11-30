package com.iris.nutrition.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * Raw shape of Open Food Facts' {@code /cgi/search.pl?json=1} response. Only
 * the fields we use are declared. Nutriment values arrive as numbers or
 * strings, so they are read as plain objects and parsed leniently.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OffSearchResponse(List<OffProduct> products) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OffProduct(
            String code,
            @JsonProperty("product_name") String productName,
            String brands,
            Map<String, Object> nutriments,
            @JsonProperty("serving_quantity") Object servingQuantity,
            @JsonProperty("serving_quantity_unit") String servingQuantityUnit
    ) { }
}
