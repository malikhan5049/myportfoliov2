package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.CommitmentRepository;
import com.okta.developer.mfg.service.dto.CommitmentDTO;
import com.okta.developer.mfg.service.mapper.CommitmentMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.Commitment}.
 */
@Service
@Transactional
public class CommitmentService {

    private static final Logger LOG = LoggerFactory.getLogger(CommitmentService.class);

    private final CommitmentRepository commitmentRepository;

    private final CommitmentMapper commitmentMapper;

    public CommitmentService(CommitmentRepository commitmentRepository, CommitmentMapper commitmentMapper) {
        this.commitmentRepository = commitmentRepository;
        this.commitmentMapper = commitmentMapper;
    }

    /**
     * Save a commitment.
     *
     * @param commitmentDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<CommitmentDTO> save(CommitmentDTO commitmentDTO) {
        LOG.debug("Request to save Commitment : {}", commitmentDTO);
        return commitmentRepository.save(commitmentMapper.toEntity(commitmentDTO)).map(commitmentMapper::toDto);
    }

    /**
     * Update a commitment.
     *
     * @param commitmentDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<CommitmentDTO> update(CommitmentDTO commitmentDTO) {
        LOG.debug("Request to update Commitment : {}", commitmentDTO);
        return commitmentRepository.save(commitmentMapper.toEntity(commitmentDTO)).map(commitmentMapper::toDto);
    }

    /**
     * Partially update a commitment.
     *
     * @param commitmentDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<CommitmentDTO> partialUpdate(CommitmentDTO commitmentDTO) {
        LOG.debug("Request to partially update Commitment : {}", commitmentDTO);

        return commitmentRepository
            .findById(commitmentDTO.getId())
            .map(existingCommitment -> {
                commitmentMapper.partialUpdate(existingCommitment, commitmentDTO);

                return existingCommitment;
            })
            .flatMap(commitmentRepository::save)
            .map(commitmentMapper::toDto);
    }

    /**
     * Get all the commitments.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<CommitmentDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all Commitments");
        return commitmentRepository.findAllBy(pageable).map(commitmentMapper::toDto);
    }

    /**
     * Returns the number of commitments available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return commitmentRepository.count();
    }

    /**
     * Get one commitment by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<CommitmentDTO> findOne(Long id) {
        LOG.debug("Request to get Commitment : {}", id);
        return commitmentRepository.findById(id).map(commitmentMapper::toDto);
    }

    /**
     * Delete the commitment by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete Commitment : {}", id);
        return commitmentRepository.deleteById(id);
    }
}
