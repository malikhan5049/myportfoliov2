package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.CardProductRepository;
import com.okta.developer.mfg.service.dto.CardProductDTO;
import com.okta.developer.mfg.service.mapper.CardProductMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.CardProduct}.
 */
@Service
@Transactional
public class CardProductService {

    private static final Logger LOG = LoggerFactory.getLogger(CardProductService.class);

    private final CardProductRepository cardProductRepository;

    private final CardProductMapper cardProductMapper;

    public CardProductService(CardProductRepository cardProductRepository, CardProductMapper cardProductMapper) {
        this.cardProductRepository = cardProductRepository;
        this.cardProductMapper = cardProductMapper;
    }

    /**
     * Save a cardProduct.
     *
     * @param cardProductDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<CardProductDTO> save(CardProductDTO cardProductDTO) {
        LOG.debug("Request to save CardProduct : {}", cardProductDTO);
        return cardProductRepository.save(cardProductMapper.toEntity(cardProductDTO)).map(cardProductMapper::toDto);
    }

    /**
     * Update a cardProduct.
     *
     * @param cardProductDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<CardProductDTO> update(CardProductDTO cardProductDTO) {
        LOG.debug("Request to update CardProduct : {}", cardProductDTO);
        return cardProductRepository.save(cardProductMapper.toEntity(cardProductDTO)).map(cardProductMapper::toDto);
    }

    /**
     * Partially update a cardProduct.
     *
     * @param cardProductDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<CardProductDTO> partialUpdate(CardProductDTO cardProductDTO) {
        LOG.debug("Request to partially update CardProduct : {}", cardProductDTO);

        return cardProductRepository
            .findById(cardProductDTO.getId())
            .map(existingCardProduct -> {
                cardProductMapper.partialUpdate(existingCardProduct, cardProductDTO);

                return existingCardProduct;
            })
            .flatMap(cardProductRepository::save)
            .map(cardProductMapper::toDto);
    }

    /**
     * Get all the cardProducts.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<CardProductDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all CardProducts");
        return cardProductRepository.findAllBy(pageable).map(cardProductMapper::toDto);
    }

    /**
     * Returns the number of cardProducts available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return cardProductRepository.count();
    }

    /**
     * Get one cardProduct by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<CardProductDTO> findOne(Long id) {
        LOG.debug("Request to get CardProduct : {}", id);
        return cardProductRepository.findById(id).map(cardProductMapper::toDto);
    }

    /**
     * Delete the cardProduct by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete CardProduct : {}", id);
        return cardProductRepository.deleteById(id);
    }
}
