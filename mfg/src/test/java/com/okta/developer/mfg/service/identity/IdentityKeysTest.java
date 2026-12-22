package com.okta.developer.mfg.service.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IdentityKeysTest {

    @Test
    void generated_token_is_url_safe_and_long_enough() {
        String token = IdentityKeys.generateToken(32);
        assertThat(token).hasSizeGreaterThanOrEqualTo(43);
        assertThat(token).matches("^[A-Za-z0-9_-]+$");
    }

    @Test
    void thousand_generated_tokens_are_unique() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            tokens.add(IdentityKeys.generateToken(32));
        }
        assertThat(tokens).hasSize(1000);
    }

    @Test
    void hash_is_deterministic_lowercase_hex_of_64_chars() {
        String hash = IdentityKeys.hashToken("abc");
        assertThat(hash).hasSize(64).matches("^[0-9a-f]{64}$");
        assertThat(IdentityKeys.hashToken("abc")).isEqualTo(hash);
        assertThat(IdentityKeys.hashToken("abd")).isNotEqualTo(hash);
    }

    @Test
    void anon_user_key_prefixes_token() {
        assertThat(IdentityKeys.anonUserKey("abc")).isEqualTo("anon:abc");
    }
}
