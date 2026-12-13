package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.SavingsEventRepository;
import com.okta.developer.mfg.service.dto.SavingsEventDTO;
import com.okta.developer.mfg.service.mapper.SavingsEventMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.SavingsEvent}.
 */
@Service
@Transactional
public class SavingsEventService {

    private static final Logger LOG = LoggerFactory.getLogger(SavingsEventService.class);

    private final SavingsEventRepository savingsEventRepository;

    private final SavingsEventMapper savingsEventMapper;

    public SavingsEventService(SavingsEventRepository savingsEventRepository, SavingsEventMapper savingsEventMapper) {
        this.savingsEventRepository = savingsEventRepository;
        this.savingsEventMapper = savingsEventMapper;
    }

    /**
     * Save a savingsEvent.
     *
     * @param savingsEventDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<SavingsEventDTO> save(SavingsEventDTO savingsEventDTO) {
        LOG.debug("Request to save SavingsEvent : {}", savingsEventDTO);
        return savingsEventRepository.save(savingsEventMapper.toEntity(savingsEventDTO)).map(savingsEventMapper::toDto);
    }

    /**
     * Update a savingsEvent.
     *
     * @param savingsEventDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<SavingsEventDTO> update(SavingsEventDTO savingsEventDTO) {
        LOG.debug("Request to update SavingsEvent : {}", savingsEventDTO);
        return savingsEventRepository.save(savingsEventMapper.toEntity(savingsEventDTO)).map(savingsEventMapper::toDto);
    }

    /**
     * Partially update a savingsEvent.
     *
     * @param savingsEventDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<SavingsEventDTO> partialUpdate(SavingsEventDTO savingsEventDTO) {
        LOG.debug("Request to partially update SavingsEvent : {}", savingsEventDTO);

        return savingsEventRepository
            .findById(savingsEventDTO.getId())
            .map(existingSavingsEvent -> {
                savingsEventMapper.partialUpdate(existingSavingsEvent, savingsEventDTO);

                return existingSavingsEvent;
            })
            .flatMap(savingsEventRepository::save)
            .map(savingsEventMapper::toDto);
    }

    /**
     * Get all the savingsEvents.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<SavingsEventDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all SavingsEvents");
        return savingsEventRepository.findAllBy(pageable).map(savingsEventMapper::toDto);
    }

    /**
     * Returns the number of savingsEvents available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return savingsEventRepository.count();
    }

    /**
     * Get one savingsEvent by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<SavingsEventDTO> findOne(Long id) {
        LOG.debug("Request to get SavingsEvent : {}", id);
        return savingsEventRepository.findById(id).map(savingsEventMapper::toDto);
    }

    /**
     * Delete the savingsEvent by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete SavingsEvent : {}", id);
        return savingsEventRepository.deleteById(id);
    }
}
