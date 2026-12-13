package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.OfferWindowRepository;
import com.okta.developer.mfg.service.dto.OfferWindowDTO;
import com.okta.developer.mfg.service.mapper.OfferWindowMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.OfferWindow}.
 */
@Service
@Transactional
public class OfferWindowService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferWindowService.class);

    private final OfferWindowRepository offerWindowRepository;

    private final OfferWindowMapper offerWindowMapper;

    public OfferWindowService(OfferWindowRepository offerWindowRepository, OfferWindowMapper offerWindowMapper) {
        this.offerWindowRepository = offerWindowRepository;
        this.offerWindowMapper = offerWindowMapper;
    }

    /**
     * Save a offerWindow.
     *
     * @param offerWindowDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<OfferWindowDTO> save(OfferWindowDTO offerWindowDTO) {
        LOG.debug("Request to save OfferWindow : {}", offerWindowDTO);
        return offerWindowRepository.save(offerWindowMapper.toEntity(offerWindowDTO)).map(offerWindowMapper::toDto);
    }

    /**
     * Update a offerWindow.
     *
     * @param offerWindowDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<OfferWindowDTO> update(OfferWindowDTO offerWindowDTO) {
        LOG.debug("Request to update OfferWindow : {}", offerWindowDTO);
        return offerWindowRepository.save(offerWindowMapper.toEntity(offerWindowDTO)).map(offerWindowMapper::toDto);
    }

    /**
     * Partially update a offerWindow.
     *
     * @param offerWindowDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<OfferWindowDTO> partialUpdate(OfferWindowDTO offerWindowDTO) {
        LOG.debug("Request to partially update OfferWindow : {}", offerWindowDTO);

        return offerWindowRepository
            .findById(offerWindowDTO.getId())
            .map(existingOfferWindow -> {
                offerWindowMapper.partialUpdate(existingOfferWindow, offerWindowDTO);

                return existingOfferWindow;
            })
            .flatMap(offerWindowRepository::save)
            .map(offerWindowMapper::toDto);
    }

    /**
     * Get all the offerWindows.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<OfferWindowDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all OfferWindows");
        return offerWindowRepository.findAllBy(pageable).map(offerWindowMapper::toDto);
    }

    /**
     * Returns the number of offerWindows available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return offerWindowRepository.count();
    }

    /**
     * Get one offerWindow by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<OfferWindowDTO> findOne(Long id) {
        LOG.debug("Request to get OfferWindow : {}", id);
        return offerWindowRepository.findById(id).map(offerWindowMapper::toDto);
    }

    /**
     * Delete the offerWindow by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete OfferWindow : {}", id);
        return offerWindowRepository.deleteById(id);
    }
}
