package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BrandNormalizerTest {

    @Test
    void normalizes_lulu_latin_and_arabic_variants_and_legal_suffixes() {
        assertThat(BrandNormalizer.normalize("LuLu")).isEqualTo("lulu");
        assertThat(BrandNormalizer.normalize("LULU LLC")).isEqualTo("lulu");
        assertThat(BrandNormalizer.normalize("Lulu   Hypermarket")).isEqualTo("lulu hypermarket");
        assertThat(BrandNormalizer.normalize("لولو")).isEqualTo("لولو");
        assertThat(BrandNormalizer.normalize("لُولُو")).isEqualTo("لولو");
    }

    @Test
    void normalizes_arabic_alef_ya_and_ta_marbuta() {
        assertThat(BrandNormalizer.normalize("أحمد")).isEqualTo(BrandNormalizer.normalize("احمد"));
        assertThat(BrandNormalizer.normalize("مصطفى")).isEqualTo(BrandNormalizer.normalize("مصطفي"));
        assertThat(BrandNormalizer.normalize("مكتبة")).isEqualTo(BrandNormalizer.normalize("مكتبه"));
        assertThat(BrandNormalizer.normalize("إكسترا")).isEqualTo("اكسترا");
    }

    @Test
    void preserves_digits_and_model_tokens() {
        assertThat(BrandNormalizer.normalize("iPhone 15 Pro")).isEqualTo("iphone 15 pro");
    }

    @Test
    void strips_protocol_www_path_and_query_from_website_host() {
        assertThat(BrandNormalizer.websiteHost("https://www.LuLu.com.sa/en/store?utm_source=x")).isEqualTo("lulu.com.sa");
        assertThat(BrandNormalizer.websiteHost("http://MCDonalds.com")).isEqualTo("mcdonalds.com");
        assertThat(BrandNormalizer.websiteHost("  WWW.Noon.com/#top ")).isEqualTo("noon.com");
        assertThat(BrandNormalizer.websiteHost("")).isEmpty();
        assertThat(BrandNormalizer.websiteHost(null)).isEmpty();
    }

    @Test
    void strips_legal_suffixes_and_punctuation() {
        assertThat(BrandNormalizer.normalize("Al Dawaa L.L.C")).isEqualTo("al dawaa");
        assertThat(BrandNormalizer.normalize("Tamimi Markets Co.")).isEqualTo("tamimi markets");
        assertThat(BrandNormalizer.normalize("Lulu Ltd")).isEqualTo("lulu");
        assertThat(BrandNormalizer.normalize("Lulu Company")).isEqualTo("lulu");
        assertThat(BrandNormalizer.normalize("Lulu Establishment")).isEqualTo("lulu");
        assertThat(BrandNormalizer.normalize("Lulu ذ.م.م")).isEqualTo("lulu");
        assertThat(BrandNormalizer.normalize("شركة التميمي")).isEqualTo("التميمي");
        assertThat(BrandNormalizer.normalize("مؤسسة العثيم")).isEqualTo("العثيم");
        assertThat(BrandNormalizer.normalize("  ")).isEmpty();
        assertThat(BrandNormalizer.normalize(null)).isEmpty();
    }
}