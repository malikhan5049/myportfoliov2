package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.OfferRepository;
import com.okta.developer.mfg.service.dto.OfferDTO;
import com.okta.developer.mfg.service.mapper.OfferMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.Offer}.
 */
@Service
@Transactional
public class OfferService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferService.class);

    private final OfferRepository offerRepository;

    private final OfferMapper offerMapper;

    public OfferService(OfferRepository offerRepository, OfferMapper offerMapper) {
        this.offerRepository = offerRepository;
        this.offerMapper = offerMapper;
    }

    /**
     * Save a offer.
     *
     * @param offerDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<OfferDTO> save(OfferDTO offerDTO) {
        LOG.debug("Request to save Offer : {}", offerDTO);
        return offerRepository.save(offerMapper.toEntity(offerDTO)).map(offerMapper::toDto);
    }

    /**
     * Update a offer.
     *
     * <p>The mapper defaults a missing {@code datasetTier} to {@code BACKGROUND} for creates. On update a missing
     * tier means "not sent by the client" (the generated edit form omits it), so the existing row's tier is kept
     * instead of demoting a CORE offer to BACKGROUND.
     *
     * @param offerDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<OfferDTO> update(OfferDTO offerDTO) {
        LOG.debug("Request to update Offer : {}", offerDTO);
        return offerRepository
            .findById(offerDTO.getId())
            .map(existingOffer -> {
                if (offerDTO.getDatasetTier() == null) {
                    offerDTO.setDatasetTier(existingOffer.getDatasetTier());
                }
                return offerMapper.toEntity(offerDTO);
            })
            .flatMap(offerRepository::save)
            .map(offerMapper::toDto);
    }

    /**
     * Partially update a offer.
     *
     * @param offerDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<OfferDTO> partialUpdate(OfferDTO offerDTO) {
        LOG.debug("Request to partially update Offer : {}", offerDTO);

        return offerRepository
            .findById(offerDTO.getId())
            .map(existingOffer -> {
                offerMapper.partialUpdate(existingOffer, offerDTO);

                return existingOffer;
            })
            .flatMap(offerRepository::save)
            .map(offerMapper::toDto);
    }

    /**
     * Get all the offers.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<OfferDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all Offers");
        return offerRepository.findAllBy(pageable).map(offerMapper::toDto);
    }

    /**
     * Returns the number of offers available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return offerRepository.count();
    }

    /**
     * Get one offer by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<OfferDTO> findOne(Long id) {
        LOG.debug("Request to get Offer : {}", id);
        return offerRepository.findById(id).map(offerMapper::toDto);
    }

    /**
     * Delete the offer by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete Offer : {}", id);
        return offerRepository.deleteById(id);
    }
}
