package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.PreferenceSignalRepository;
import com.okta.developer.mfg.service.dto.PreferenceSignalDTO;
import com.okta.developer.mfg.service.mapper.PreferenceSignalMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.PreferenceSignal}.
 */
@Service
@Transactional
public class PreferenceSignalService {

    private static final Logger LOG = LoggerFactory.getLogger(PreferenceSignalService.class);

    private final PreferenceSignalRepository preferenceSignalRepository;

    private final PreferenceSignalMapper preferenceSignalMapper;

    public PreferenceSignalService(PreferenceSignalRepository preferenceSignalRepository, PreferenceSignalMapper preferenceSignalMapper) {
        this.preferenceSignalRepository = preferenceSignalRepository;
        this.preferenceSignalMapper = preferenceSignalMapper;
    }

    /**
     * Save a preferenceSignal.
     *
     * @param preferenceSignalDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<PreferenceSignalDTO> save(PreferenceSignalDTO preferenceSignalDTO) {
        LOG.debug("Request to save PreferenceSignal : {}", preferenceSignalDTO);
        return preferenceSignalRepository.save(preferenceSignalMapper.toEntity(preferenceSignalDTO)).map(preferenceSignalMapper::toDto);
    }

    /**
     * Update a preferenceSignal.
     *
     * @param preferenceSignalDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<PreferenceSignalDTO> update(PreferenceSignalDTO preferenceSignalDTO) {
        LOG.debug("Request to update PreferenceSignal : {}", preferenceSignalDTO);
        return preferenceSignalRepository.save(preferenceSignalMapper.toEntity(preferenceSignalDTO)).map(preferenceSignalMapper::toDto);
    }

    /**
     * Partially update a preferenceSignal.
     *
     * @param preferenceSignalDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<PreferenceSignalDTO> partialUpdate(PreferenceSignalDTO preferenceSignalDTO) {
        LOG.debug("Request to partially update PreferenceSignal : {}", preferenceSignalDTO);

        return preferenceSignalRepository
            .findById(preferenceSignalDTO.getId())
            .map(existingPreferenceSignal -> {
                preferenceSignalMapper.partialUpdate(existingPreferenceSignal, preferenceSignalDTO);

                return existingPreferenceSignal;
            })
            .flatMap(preferenceSignalRepository::save)
            .map(preferenceSignalMapper::toDto);
    }

    /**
     * Get all the preferenceSignals.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<PreferenceSignalDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all PreferenceSignals");
        return preferenceSignalRepository.findAllBy(pageable).map(preferenceSignalMapper::toDto);
    }

    /**
     * Returns the number of preferenceSignals available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return preferenceSignalRepository.count();
    }

    /**
     * Get one preferenceSignal by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<PreferenceSignalDTO> findOne(Long id) {
        LOG.debug("Request to get PreferenceSignal : {}", id);
        return preferenceSignalRepository.findById(id).map(preferenceSignalMapper::toDto);
    }

    /**
     * Delete the preferenceSignal by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete PreferenceSignal : {}", id);
        return preferenceSignalRepository.deleteById(id);
    }
}
