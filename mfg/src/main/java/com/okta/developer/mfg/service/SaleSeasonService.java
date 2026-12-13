package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.service.dto.SaleSeasonDTO;
import com.okta.developer.mfg.service.mapper.SaleSeasonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.SaleSeason}.
 */
@Service
@Transactional
public class SaleSeasonService {

    private static final Logger LOG = LoggerFactory.getLogger(SaleSeasonService.class);

    private final SaleSeasonRepository saleSeasonRepository;

    private final SaleSeasonMapper saleSeasonMapper;

    public SaleSeasonService(SaleSeasonRepository saleSeasonRepository, SaleSeasonMapper saleSeasonMapper) {
        this.saleSeasonRepository = saleSeasonRepository;
        this.saleSeasonMapper = saleSeasonMapper;
    }

    /**
     * Save a saleSeason.
     *
     * @param saleSeasonDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<SaleSeasonDTO> save(SaleSeasonDTO saleSeasonDTO) {
        LOG.debug("Request to save SaleSeason : {}", saleSeasonDTO);
        return saleSeasonRepository.save(saleSeasonMapper.toEntity(saleSeasonDTO)).map(saleSeasonMapper::toDto);
    }

    /**
     * Update a saleSeason.
     *
     * @param saleSeasonDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<SaleSeasonDTO> update(SaleSeasonDTO saleSeasonDTO) {
        LOG.debug("Request to update SaleSeason : {}", saleSeasonDTO);
        return saleSeasonRepository.save(saleSeasonMapper.toEntity(saleSeasonDTO)).map(saleSeasonMapper::toDto);
    }

    /**
     * Partially update a saleSeason.
     *
     * @param saleSeasonDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<SaleSeasonDTO> partialUpdate(SaleSeasonDTO saleSeasonDTO) {
        LOG.debug("Request to partially update SaleSeason : {}", saleSeasonDTO);

        return saleSeasonRepository
            .findById(saleSeasonDTO.getId())
            .map(existingSaleSeason -> {
                saleSeasonMapper.partialUpdate(existingSaleSeason, saleSeasonDTO);

                return existingSaleSeason;
            })
            .flatMap(saleSeasonRepository::save)
            .map(saleSeasonMapper::toDto);
    }

    /**
     * Get all the saleSeasons.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<SaleSeasonDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all SaleSeasons");
        return saleSeasonRepository.findAllBy(pageable).map(saleSeasonMapper::toDto);
    }

    /**
     * Returns the number of saleSeasons available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return saleSeasonRepository.count();
    }

    /**
     * Get one saleSeason by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<SaleSeasonDTO> findOne(Long id) {
        LOG.debug("Request to get SaleSeason : {}", id);
        return saleSeasonRepository.findById(id).map(saleSeasonMapper::toDto);
    }

    /**
     * Delete the saleSeason by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete SaleSeason : {}", id);
        return saleSeasonRepository.deleteById(id);
    }
}
