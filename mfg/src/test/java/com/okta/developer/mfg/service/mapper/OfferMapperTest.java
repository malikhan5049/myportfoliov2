package com.okta.developer.mfg.service.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.service.dto.OfferDTO;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

/**
 * Pins the generated OfferDTO &lt;-&gt; Offer mapping for {@code dataset_tier}: generated admin CRUD must not silently
 * demote a CORE offer to BACKGROUND on save, update or partial update, and reads must expose the stored tier.
 */
class OfferMapperTest {

    private final OfferMapper mapper = Mappers.getMapper(OfferMapper.class);

    @Test
    void toDto_exposes_the_entity_dataset_tier() {
        Offer offer = new Offer().datasetTier(DatasetTier.CORE);
        assertThat(mapper.toDto(offer).getDatasetTier()).isEqualTo(DatasetTier.CORE);
    }

    @Test
    void toEntity_copies_the_dto_dataset_tier() {
        OfferDTO dto = new OfferDTO();
        dto.setDatasetTier(DatasetTier.CORE);
        assertThat(mapper.toEntity(dto).getDatasetTier()).isEqualTo(DatasetTier.CORE);
    }

    @Test
    void partialUpdate_keeps_core_when_absent_and_copies_an_explicit_tier() {
        Offer existing = new Offer().datasetTier(DatasetTier.CORE);
        OfferDTO patchWithoutTier = new OfferDTO();
        patchWithoutTier.setDatasetTier(null);
        mapper.partialUpdate(existing, patchWithoutTier);
        assertThat(existing.getDatasetTier()).isEqualTo(DatasetTier.CORE);

        OfferDTO patchWithBackground = new OfferDTO();
        patchWithBackground.setDatasetTier(DatasetTier.BACKGROUND);
        mapper.partialUpdate(existing, patchWithBackground);
        assertThat(existing.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
    }

    @Test
    void a_new_dto_defaults_to_background_and_the_entity_never_stores_null() {
        assertThat(new OfferDTO().getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        Offer offer = new Offer();
        offer.setDatasetTier(null);
        assertThat(offer.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
    }
}
