package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class LifecycleLockRepositoryIT {

    @Autowired
    LifecycleLockRepository locks;

    @Test
    void tryAcquire_is_exclusive_and_release_frees_the_lock() {
        var first = locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block();
        assertThat(first).isNotNull();
        assertThat(locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block()).isNull();
        locks.release(first).block();
        var second = locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block();
        assertThat(second).isNotNull();
        locks.release(second).block();
    }
}
