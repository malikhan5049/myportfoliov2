package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.CommitmentItemRepository;
import com.okta.developer.mfg.service.dto.CommitmentItemDTO;
import com.okta.developer.mfg.service.mapper.CommitmentItemMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.CommitmentItem}.
 */
@Service
@Transactional
public class CommitmentItemService {

    private static final Logger LOG = LoggerFactory.getLogger(CommitmentItemService.class);

    private final CommitmentItemRepository commitmentItemRepository;

    private final CommitmentItemMapper commitmentItemMapper;

    public CommitmentItemService(CommitmentItemRepository commitmentItemRepository, CommitmentItemMapper commitmentItemMapper) {
        this.commitmentItemRepository = commitmentItemRepository;
        this.commitmentItemMapper = commitmentItemMapper;
    }

    /**
     * Save a commitmentItem.
     *
     * @param commitmentItemDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<CommitmentItemDTO> save(CommitmentItemDTO commitmentItemDTO) {
        LOG.debug("Request to save CommitmentItem : {}", commitmentItemDTO);
        return commitmentItemRepository.save(commitmentItemMapper.toEntity(commitmentItemDTO)).map(commitmentItemMapper::toDto);
    }

    /**
     * Update a commitmentItem.
     *
     * @param commitmentItemDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<CommitmentItemDTO> update(CommitmentItemDTO commitmentItemDTO) {
        LOG.debug("Request to update CommitmentItem : {}", commitmentItemDTO);
        return commitmentItemRepository.save(commitmentItemMapper.toEntity(commitmentItemDTO)).map(commitmentItemMapper::toDto);
    }

    /**
     * Partially update a commitmentItem.
     *
     * @param commitmentItemDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<CommitmentItemDTO> partialUpdate(CommitmentItemDTO commitmentItemDTO) {
        LOG.debug("Request to partially update CommitmentItem : {}", commitmentItemDTO);

        return commitmentItemRepository
            .findById(commitmentItemDTO.getId())
            .map(existingCommitmentItem -> {
                commitmentItemMapper.partialUpdate(existingCommitmentItem, commitmentItemDTO);

                return existingCommitmentItem;
            })
            .flatMap(commitmentItemRepository::save)
            .map(commitmentItemMapper::toDto);
    }

    /**
     * Get all the commitmentItems.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<CommitmentItemDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all CommitmentItems");
        return commitmentItemRepository.findAllBy(pageable).map(commitmentItemMapper::toDto);
    }

    /**
     * Returns the number of commitmentItems available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return commitmentItemRepository.count();
    }

    /**
     * Get one commitmentItem by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<CommitmentItemDTO> findOne(Long id) {
        LOG.debug("Request to get CommitmentItem : {}", id);
        return commitmentItemRepository.findById(id).map(commitmentItemMapper::toDto);
    }

    /**
     * Delete the commitmentItem by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete CommitmentItem : {}", id);
        return commitmentItemRepository.deleteById(id);
    }
}
