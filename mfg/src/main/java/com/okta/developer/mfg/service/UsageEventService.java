package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.UsageEventRepository;
import com.okta.developer.mfg.service.dto.UsageEventDTO;
import com.okta.developer.mfg.service.mapper.UsageEventMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.UsageEvent}.
 */
@Service
@Transactional
public class UsageEventService {

    private static final Logger LOG = LoggerFactory.getLogger(UsageEventService.class);

    private final UsageEventRepository usageEventRepository;

    private final UsageEventMapper usageEventMapper;

    public UsageEventService(UsageEventRepository usageEventRepository, UsageEventMapper usageEventMapper) {
        this.usageEventRepository = usageEventRepository;
        this.usageEventMapper = usageEventMapper;
    }

    /**
     * Save a usageEvent.
     *
     * @param usageEventDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<UsageEventDTO> save(UsageEventDTO usageEventDTO) {
        LOG.debug("Request to save UsageEvent : {}", usageEventDTO);
        return usageEventRepository.save(usageEventMapper.toEntity(usageEventDTO)).map(usageEventMapper::toDto);
    }

    /**
     * Update a usageEvent.
     *
     * @param usageEventDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<UsageEventDTO> update(UsageEventDTO usageEventDTO) {
        LOG.debug("Request to update UsageEvent : {}", usageEventDTO);
        return usageEventRepository.save(usageEventMapper.toEntity(usageEventDTO)).map(usageEventMapper::toDto);
    }

    /**
     * Partially update a usageEvent.
     *
     * @param usageEventDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<UsageEventDTO> partialUpdate(UsageEventDTO usageEventDTO) {
        LOG.debug("Request to partially update UsageEvent : {}", usageEventDTO);

        return usageEventRepository
            .findById(usageEventDTO.getId())
            .map(existingUsageEvent -> {
                usageEventMapper.partialUpdate(existingUsageEvent, usageEventDTO);

                return existingUsageEvent;
            })
            .flatMap(usageEventRepository::save)
            .map(usageEventMapper::toDto);
    }

    /**
     * Get all the usageEvents.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<UsageEventDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all UsageEvents");
        return usageEventRepository.findAllBy(pageable).map(usageEventMapper::toDto);
    }

    /**
     * Returns the number of usageEvents available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return usageEventRepository.count();
    }

    /**
     * Get one usageEvent by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<UsageEventDTO> findOne(Long id) {
        LOG.debug("Request to get UsageEvent : {}", id);
        return usageEventRepository.findById(id).map(usageEventMapper::toDto);
    }

    /**
     * Delete the usageEvent by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete UsageEvent : {}", id);
        return usageEventRepository.deleteById(id);
    }
}
