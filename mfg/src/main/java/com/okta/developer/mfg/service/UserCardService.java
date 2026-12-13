package com.okta.developer.mfg.service;

import com.okta.developer.mfg.repository.UserCardRepository;
import com.okta.developer.mfg.service.dto.UserCardDTO;
import com.okta.developer.mfg.service.mapper.UserCardMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Service Implementation for managing {@link com.okta.developer.mfg.domain.UserCard}.
 */
@Service
@Transactional
public class UserCardService {

    private static final Logger LOG = LoggerFactory.getLogger(UserCardService.class);

    private final UserCardRepository userCardRepository;

    private final UserCardMapper userCardMapper;

    public UserCardService(UserCardRepository userCardRepository, UserCardMapper userCardMapper) {
        this.userCardRepository = userCardRepository;
        this.userCardMapper = userCardMapper;
    }

    /**
     * Save a userCard.
     *
     * @param userCardDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<UserCardDTO> save(UserCardDTO userCardDTO) {
        LOG.debug("Request to save UserCard : {}", userCardDTO);
        return userCardRepository.save(userCardMapper.toEntity(userCardDTO)).map(userCardMapper::toDto);
    }

    /**
     * Update a userCard.
     *
     * @param userCardDTO the entity to save.
     * @return the persisted entity.
     */
    public Mono<UserCardDTO> update(UserCardDTO userCardDTO) {
        LOG.debug("Request to update UserCard : {}", userCardDTO);
        return userCardRepository.save(userCardMapper.toEntity(userCardDTO)).map(userCardMapper::toDto);
    }

    /**
     * Partially update a userCard.
     *
     * @param userCardDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Mono<UserCardDTO> partialUpdate(UserCardDTO userCardDTO) {
        LOG.debug("Request to partially update UserCard : {}", userCardDTO);

        return userCardRepository
            .findById(userCardDTO.getId())
            .map(existingUserCard -> {
                userCardMapper.partialUpdate(existingUserCard, userCardDTO);

                return existingUserCard;
            })
            .flatMap(userCardRepository::save)
            .map(userCardMapper::toDto);
    }

    /**
     * Get all the userCards.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Flux<UserCardDTO> findAll(Pageable pageable) {
        LOG.debug("Request to get all UserCards");
        return userCardRepository.findAllBy(pageable).map(userCardMapper::toDto);
    }

    /**
     * Returns the number of userCards available.
     * @return the number of entities in the database.
     *
     */
    public Mono<Long> countAll() {
        return userCardRepository.count();
    }

    /**
     * Get one userCard by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Mono<UserCardDTO> findOne(Long id) {
        LOG.debug("Request to get UserCard : {}", id);
        return userCardRepository.findById(id).map(userCardMapper::toDto);
    }

    /**
     * Delete the userCard by id.
     *
     * @param id the id of the entity.
     * @return a Mono to signal the deletion
     */
    public Mono<Void> delete(Long id) {
        LOG.debug("Request to delete UserCard : {}", id);
        return userCardRepository.deleteById(id);
    }
}
