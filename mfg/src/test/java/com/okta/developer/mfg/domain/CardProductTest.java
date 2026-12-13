package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.CardProductTestSamples.*;
import static com.okta.developer.mfg.domain.EligibilityRuleTestSamples.*;
import static com.okta.developer.mfg.domain.UserCardTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CardProductTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(CardProduct.class);
        CardProduct cardProduct1 = getCardProductSample1();
        CardProduct cardProduct2 = new CardProduct();
        assertThat(cardProduct1).isNotEqualTo(cardProduct2);

        cardProduct2.setId(cardProduct1.getId());
        assertThat(cardProduct1).isEqualTo(cardProduct2);

        cardProduct2 = getCardProductSample2();
        assertThat(cardProduct1).isNotEqualTo(cardProduct2);
    }

    @Test
    void userCardsTest() {
        CardProduct cardProduct = getCardProductRandomSampleGenerator();
        UserCard userCardBack = getUserCardRandomSampleGenerator();

        cardProduct.addUserCards(userCardBack);
        assertThat(cardProduct.getUserCardses()).containsOnly(userCardBack);
        assertThat(userCardBack.getCardProduct()).isEqualTo(cardProduct);

        cardProduct.removeUserCards(userCardBack);
        assertThat(cardProduct.getUserCardses()).doesNotContain(userCardBack);
        assertThat(userCardBack.getCardProduct()).isNull();

        cardProduct.userCardses(new HashSet<>(Set.of(userCardBack)));
        assertThat(cardProduct.getUserCardses()).containsOnly(userCardBack);
        assertThat(userCardBack.getCardProduct()).isEqualTo(cardProduct);

        cardProduct.setUserCardses(new HashSet<>());
        assertThat(cardProduct.getUserCardses()).doesNotContain(userCardBack);
        assertThat(userCardBack.getCardProduct()).isNull();
    }

    @Test
    void eligibilityRulesTest() {
        CardProduct cardProduct = getCardProductRandomSampleGenerator();
        EligibilityRule eligibilityRuleBack = getEligibilityRuleRandomSampleGenerator();

        cardProduct.addEligibilityRules(eligibilityRuleBack);
        assertThat(cardProduct.getEligibilityRuleses()).containsOnly(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getCardProduct()).isEqualTo(cardProduct);

        cardProduct.removeEligibilityRules(eligibilityRuleBack);
        assertThat(cardProduct.getEligibilityRuleses()).doesNotContain(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getCardProduct()).isNull();

        cardProduct.eligibilityRuleses(new HashSet<>(Set.of(eligibilityRuleBack)));
        assertThat(cardProduct.getEligibilityRuleses()).containsOnly(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getCardProduct()).isEqualTo(cardProduct);

        cardProduct.setEligibilityRuleses(new HashSet<>());
        assertThat(cardProduct.getEligibilityRuleses()).doesNotContain(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getCardProduct()).isNull();
    }
}
