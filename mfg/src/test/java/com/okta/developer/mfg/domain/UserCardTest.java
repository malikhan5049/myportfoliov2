package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.CardProductTestSamples.*;
import static com.okta.developer.mfg.domain.UserCardTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class UserCardTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(UserCard.class);
        UserCard userCard1 = getUserCardSample1();
        UserCard userCard2 = new UserCard();
        assertThat(userCard1).isNotEqualTo(userCard2);

        userCard2.setId(userCard1.getId());
        assertThat(userCard1).isEqualTo(userCard2);

        userCard2 = getUserCardSample2();
        assertThat(userCard1).isNotEqualTo(userCard2);
    }

    @Test
    void cardProductTest() {
        UserCard userCard = getUserCardRandomSampleGenerator();
        CardProduct cardProductBack = getCardProductRandomSampleGenerator();

        userCard.setCardProduct(cardProductBack);
        assertThat(userCard.getCardProduct()).isEqualTo(cardProductBack);

        userCard.cardProduct(null);
        assertThat(userCard.getCardProduct()).isNull();
    }
}
