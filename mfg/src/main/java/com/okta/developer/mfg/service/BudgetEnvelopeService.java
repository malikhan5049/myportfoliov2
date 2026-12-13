package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.BudgetEnvelopeRepository;
import com.okta.developer.mfg.service.dto.BudgetEnvelopeDTO;
import com.okta.developer.mfg.service.mapper.BudgetEnvelopeMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.BudgetEnvelope}.
 */
@Service
@Transactional
public class BudgetEnvelopeService {

    private static final Logger LOG = LoggerFactory.getLogger(BudgetEnvelopeService.class);

    private final BudgetEnvelopeRepository budgetEnvelopeRepository;

    private final BudgetEnvelopeMapper budgetEnvelopeMapper;

    public BudgetEnvelopeService(BudgetEnvelopeRepository budgetEnvelopeRepository, BudgetEnvelopeMapper budgetEnvelopeMapper) {
        this.budgetEnvelopeRepository = budgetEnvelopeRepository;
        this.budgetEnvelopeMapper = budgetEnvelopeMapper;
    }

    /**
     * Save a budgetEnvelope.
     *
     * @param budgetEnvelopeDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<BudgetEnvelopeDTO> save(BudgetEnvelopeDTO budgetEnvelopeDTO) {
        LOG.debug("Request to save BudgetEnvelope : {}", budgetEnvelopeDTO);
        return budgetEnvelopeRepository.save(budgetEnvelopeMapper.toEntity(budgetEnvelopeDTO)).map(budgetEnvelopeMapper::toDto);
    }

    /**
     * Update a budgetEnvelope.
     *
     * @param budgetEnvelopeDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<BudgetEnvelopeDTO> update(BudgetEnvelopeDTO budgetEnvelopeDTO) {
        LOG.debug("Request to update BudgetEnvelope : {}", budgetEnvelopeDTO);
        return budgetEnvelopeRepository.save(budgetEnvelopeMapper.toEntity(budgetEnvelopeDTO)).map(budgetEnvelopeMapper::toDto);
    }

    /**
     * Partially update a budgetEnvelope.
     *
     * @param budgetEnvelopeDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<BudgetEnvelopeDTO> partialUpdate(BudgetEnvelopeDTO budgetEnvelopeDTO) {
        LOG.debug("Request to partially update BudgetEnvelope : {}", budgetEnvelopeDTO);

        return budgetEnvelopeRepository
            .findById(budgetEnvelopeDTO.getId())
            .map(existingBudgetEnvelope -> {
                budgetEnvelopeMapper.partialUpdate(existingBudgetEnvelope, budgetEnvelopeDTO);

                return existingBudgetEnvelope;
            })
            .flatMap(budgetEnvelopeRepository::save)
            .map(budgetEnvelopeMapper::toDto);
    }

    /**
     * Get all the budgetEnvelopes.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<BudgetEnvelopeDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all BudgetEnvelopes");
        return budgetEnvelopeRepository.findAllBy(pageable).map(budgetEnvelopeMapper::toDto);
    }

    /**
     * Returns the number of budgetEnvelopes available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return budgetEnvelopeRepository.count();
    }

    /**
     * Get one budgetEnvelope by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<BudgetEnvelopeDTO> findOne(Long id) {
        LOG.debug("Request to get BudgetEnvelope : {}", id);
        return budgetEnvelopeRepository.findById(id).map(budgetEnvelopeMapper::toDto);
    }

    /**
     * Delete the budgetEnvelope by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete BudgetEnvelope : {}", id);
        return budgetEnvelopeRepository.deleteById(id);
    }
}
