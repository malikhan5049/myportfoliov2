package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.MembershipProgrammeRepository;
import com.okta.developer.mfg.service.dto.MembershipProgrammeDTO;
import com.okta.developer.mfg.service.mapper.MembershipProgrammeMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.MembershipProgramme}.
 */
@Service
@Transactional
public class MembershipProgrammeService {

    private static final Logger LOG = LoggerFactory.getLogger(MembershipProgrammeService.class);

    private final MembershipProgrammeRepository membershipProgrammeRepository;

    private final MembershipProgrammeMapper membershipProgrammeMapper;

    public MembershipProgrammeService(
        MembershipProgrammeRepository membershipProgrammeRepository,
        MembershipProgrammeMapper membershipProgrammeMapper
    ) {
        this.membershipProgrammeRepository = membershipProgrammeRepository;
        this.membershipProgrammeMapper = membershipProgrammeMapper;
    }

    /**
     * Save a membershipProgramme.
     *
     * @param membershipProgrammeDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<MembershipProgrammeDTO> save(MembershipProgrammeDTO membershipProgrammeDTO) {
        LOG.debug("Request to save MembershipProgramme : {}", membershipProgrammeDTO);
        return membershipProgrammeRepository
            .save(membershipProgrammeMapper.toEntity(membershipProgrammeDTO))
            .map(membershipProgrammeMapper::toDto);
    }

    /**
     * Update a membershipProgramme.
     *
     * @param membershipProgrammeDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<MembershipProgrammeDTO> update(MembershipProgrammeDTO membershipProgrammeDTO) {
        LOG.debug("Request to update MembershipProgramme : {}", membershipProgrammeDTO);
        return membershipProgrammeRepository
            .save(membershipProgrammeMapper.toEntity(membershipProgrammeDTO))
            .map(membershipProgrammeMapper::toDto);
    }

    /**
     * Partially update a membershipProgramme.
     *
     * @param membershipProgrammeDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<MembershipProgrammeDTO> partialUpdate(MembershipProgrammeDTO membershipProgrammeDTO) {
        LOG.debug("Request to partially update MembershipProgramme : {}", membershipProgrammeDTO);

        return membershipProgrammeRepository
            .findById(membershipProgrammeDTO.getId())
            .map(existingMembershipProgramme -> {
                membershipProgrammeMapper.partialUpdate(existingMembershipProgramme, membershipProgrammeDTO);

                return existingMembershipProgramme;
            })
            .flatMap(membershipProgrammeRepository::save)
            .map(membershipProgrammeMapper::toDto);
    }

    /**
     * Get all the membershipProgrammes.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<MembershipProgrammeDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all MembershipProgrammes");
        return membershipProgrammeRepository.findAllBy(pageable).map(membershipProgrammeMapper::toDto);
    }

    /**
     * Returns the number of membershipProgrammes available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return membershipProgrammeRepository.count();
    }

    /**
     * Get one membershipProgramme by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<MembershipProgrammeDTO> findOne(Long id) {
        LOG.debug("Request to get MembershipProgramme : {}", id);
        return membershipProgrammeRepository.findById(id).map(membershipProgrammeMapper::toDto);
    }

    /**
     * Delete the membershipProgramme by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete MembershipProgramme : {}", id);
        return membershipProgrammeRepository.deleteById(id);
    }
}
