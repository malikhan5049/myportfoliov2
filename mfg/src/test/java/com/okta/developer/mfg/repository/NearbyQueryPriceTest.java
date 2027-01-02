package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NearbyQueryPriceTest {

    @Test
    void legacyConstructorLeavesPriceBoundsNull() {
        NearbyQuery query = new NearbyQuery(
            24.7136,
            46.6753,
            5000,
            null,
            null,
            20,
            Set.of(),
            "coffee",
            List.of(),
            "SA",
            Set.of(),
            0,
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of()
        );

        assertThat(query.minPrice()).isNull();
        assertThat(query.maxPrice()).isNull();
    }

    @Test
    void withLimitAndOffsetPreservePriceBounds() {
        NearbyQuery query = new NearbyQuery(
            24.7136,
            46.6753,
            5000,
            null,
            null,
            20,
            Set.of(),
            "coffee",
            List.of(),
            "SA",
            Set.of(),
            0,
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            new BigDecimal("10"),
            new BigDecimal("100")
        );

        NearbyQuery limited = query.withLimit(5);
        assertThat(limited.limit()).isEqualTo(5);
        assertThat(limited.minPrice()).isEqualByComparingTo("10");
        assertThat(limited.maxPrice()).isEqualByComparingTo("100");

        NearbyQuery offset = query.withOffset(30);
        assertThat(offset.offset()).isEqualTo(30);
        assertThat(offset.minPrice()).isEqualByComparingTo("10");
        assertThat(offset.maxPrice()).isEqualByComparingTo("100");
    }
}
