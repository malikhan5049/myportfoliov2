package com.okta.developer.mfg.service.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.service.dto.OfferDTO;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

/**
 * Pins the generated OfferDTO &lt;-&gt; Offer mapping for {@code dataset_tier}: an omitted tier (null DTO property)
 * must default to BACKGROUND on create/PUT and be skipped by partial update, while an explicit tier always round-trips.
 */
class OfferDatasetTierMapperTest {

    private final OfferMapper mapper = Mappers.getMapper(OfferMapper.class);

    @Test
    void toEntity_defaults_an_omitted_tier_to_background() {
        OfferDTO dto = new OfferDTO();
        assertThat(dto.getDatasetTier()).isNull();
        assertThat(mapper.toEntity(dto).getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
    }

    @Test
    void toEntity_copies_an_explicit_core_tier() {
        OfferDTO dto = new OfferDTO();
        dto.setDatasetTier(DatasetTier.CORE);
        assertThat(mapper.toEntity(dto).getDatasetTier()).isEqualTo(DatasetTier.CORE);
    }

    @Test
    void toDto_exposes_the_entity_dataset_tier() {
        Offer offer = new Offer().datasetTier(DatasetTier.CORE);
        assertThat(mapper.toDto(offer).getDatasetTier()).isEqualTo(DatasetTier.CORE);
    }

    @Test
    void partialUpdate_skips_an_omitted_tier_and_copies_an_explicit_one() {
        Offer existing = new Offer().datasetTier(DatasetTier.CORE);
        OfferDTO patchWithoutTier = new OfferDTO();
        assertThat(patchWithoutTier.getDatasetTier()).isNull();
        mapper.partialUpdate(existing, patchWithoutTier);
        assertThat(existing.getDatasetTier()).isEqualTo(DatasetTier.CORE);

        OfferDTO patchWithBackground = new OfferDTO();
        patchWithBackground.setDatasetTier(DatasetTier.BACKGROUND);
        mapper.partialUpdate(existing, patchWithBackground);
        assertThat(existing.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
    }

    @Test
    void the_entity_defaults_to_background_and_never_stores_null() {
        Offer offer = new Offer();
        assertThat(offer.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        offer.setDatasetTier(null);
        assertThat(offer.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
    }
}
