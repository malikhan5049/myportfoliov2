package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.EligibilityRuleRepository;
import com.okta.developer.mfg.service.dto.EligibilityRuleDTO;
import com.okta.developer.mfg.service.mapper.EligibilityRuleMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.EligibilityRule}.
 */
@Service
@Transactional
public class EligibilityRuleService {

    private static final Logger LOG = LoggerFactory.getLogger(EligibilityRuleService.class);

    private final EligibilityRuleRepository eligibilityRuleRepository;

    private final EligibilityRuleMapper eligibilityRuleMapper;

    public EligibilityRuleService(EligibilityRuleRepository eligibilityRuleRepository, EligibilityRuleMapper eligibilityRuleMapper) {
        this.eligibilityRuleRepository = eligibilityRuleRepository;
        this.eligibilityRuleMapper = eligibilityRuleMapper;
    }

    /**
     * Save a eligibilityRule.
     *
     * @param eligibilityRuleDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<EligibilityRuleDTO> save(EligibilityRuleDTO eligibilityRuleDTO) {
        LOG.debug("Request to save EligibilityRule : {}", eligibilityRuleDTO);
        return eligibilityRuleRepository.save(eligibilityRuleMapper.toEntity(eligibilityRuleDTO)).map(eligibilityRuleMapper::toDto);
    }

    /**
     * Update a eligibilityRule.
     *
     * @param eligibilityRuleDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<EligibilityRuleDTO> update(EligibilityRuleDTO eligibilityRuleDTO) {
        LOG.debug("Request to update EligibilityRule : {}", eligibilityRuleDTO);
        return eligibilityRuleRepository.save(eligibilityRuleMapper.toEntity(eligibilityRuleDTO)).map(eligibilityRuleMapper::toDto);
    }

    /**
     * Partially update a eligibilityRule.
     *
     * @param eligibilityRuleDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<EligibilityRuleDTO> partialUpdate(EligibilityRuleDTO eligibilityRuleDTO) {
        LOG.debug("Request to partially update EligibilityRule : {}", eligibilityRuleDTO);

        return eligibilityRuleRepository
            .findById(eligibilityRuleDTO.getId())
            .map(existingEligibilityRule -> {
                eligibilityRuleMapper.partialUpdate(existingEligibilityRule, eligibilityRuleDTO);

                return existingEligibilityRule;
            })
            .flatMap(eligibilityRuleRepository::save)
            .map(eligibilityRuleMapper::toDto);
    }

    /**
     * Get all the eligibilityRules.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<EligibilityRuleDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all EligibilityRules");
        return eligibilityRuleRepository.findAllBy(pageable).map(eligibilityRuleMapper::toDto);
    }

    /**
     * Returns the number of eligibilityRules available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return eligibilityRuleRepository.count();
    }

    /**
     * Get one eligibilityRule by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<EligibilityRuleDTO> findOne(Long id) {
        LOG.debug("Request to get EligibilityRule : {}", id);
        return eligibilityRuleRepository.findById(id).map(eligibilityRuleMapper::toDto);
    }

    /**
     * Delete the eligibilityRule by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete EligibilityRule : {}", id);
        return eligibilityRuleRepository.deleteById(id);
    }
}
