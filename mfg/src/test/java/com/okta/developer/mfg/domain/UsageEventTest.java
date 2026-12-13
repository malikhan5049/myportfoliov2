package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.UsageEventTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class UsageEventTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(UsageEvent.class);
        UsageEvent usageEvent1 = getUsageEventSample1();
        UsageEvent usageEvent2 = new UsageEvent();
        assertThat(usageEvent1).isNotEqualTo(usageEvent2);

        usageEvent2.setId(usageEvent1.getId());
        assertThat(usageEvent1).isEqualTo(usageEvent2);

        usageEvent2 = getUsageEventSample2();
        assertThat(usageEvent1).isNotEqualTo(usageEvent2);
    }
}
