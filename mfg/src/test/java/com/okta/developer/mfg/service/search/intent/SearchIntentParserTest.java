package com.okta.developer.mfg.service.search.intent;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SearchIntentParserTest {

    private final SearchIntentParser parser = new SearchIntentParser();

    @Test
    void parsesEnglishCategoryBudgetAndCity() {
        SearchIntent intent = parser.parse("coffee under 50 in Riyadh");

        assertThat(intent.categories()).contains(OfferCategory.DINING);
        assertThat(intent.keywords()).isEqualTo("coffee");
        assertThat(intent.maxPrice()).isEqualByComparingTo("50");
        assertThat(intent.minPrice()).isNull();
        assertThat(intent.latitude()).isEqualTo(24.7136);
        assertThat(intent.longitude()).isEqualTo(46.6753);
        assertThat(intent.countryCode()).isEqualTo("SA");
    }

    @Test
    void parsesArabicCategoryCheapAndCity() {
        SearchIntent intent = parser.parse("قهوة رخيصة في الرياض");

        assertThat(intent.categories()).contains(OfferCategory.DINING);
        assertThat(intent.keywords()).isEqualTo("قهوة");
        assertThat(intent.maxPrice()).isEqualByComparingTo(SearchIntentParser.CHEAP_DEFAULT_MAX_PRICE);
        assertThat(intent.latitude()).isEqualTo(24.7136);
        assertThat(intent.countryCode()).isEqualTo("SA");
    }

    @Test
    void parsesArabicNumericBudget() {
        SearchIntent intent = parser.parse("مطعم أقل من 50 في جدة");

        assertThat(intent.categories()).contains(OfferCategory.DINING);
        assertThat(intent.maxPrice()).isEqualByComparingTo("50");
        assertThat(intent.latitude()).isEqualTo(21.4858);
        assertThat(intent.keywords()).isEqualTo("مطعم");
    }

    @Test
    void parsesCheapDefaultMaxPrice() {
        SearchIntent intent = parser.parse("cheap food");

        assertThat(intent.categories()).contains(OfferCategory.DINING);
        assertThat(intent.maxPrice()).isEqualByComparingTo("100");
        assertThat(intent.keywords()).isEqualTo("food");
    }

    @Test
    void parsesMinPriceBinding() {
        SearchIntent intent = parser.parse("over 200");

        assertThat(intent.minPrice()).isEqualByComparingTo(new BigDecimal("200"));
        assertThat(intent.maxPrice()).isNull();
    }

    @Test
    void parsesRadiusWithUnitAndClamps() {
        SearchIntent intent = parser.parse("restaurant within 5 km");

        assertThat(intent.categories()).contains(OfferCategory.DINING);
        assertThat(intent.radiusMetres()).isEqualTo(5000);
        assertThat(intent.keywords()).isEqualTo("restaurant");

        assertThat(parser.parse("within 0.1 km").radiusMetres()).isEqualTo(1000);
        assertThat(parser.parse("radius 100 km").radiusMetres()).isEqualTo(50000);
    }

    @Test
    void parsesBareRadiusAsKilometres() {
        assertThat(parser.parse("radius 5").radiusMetres()).isEqualTo(5000);
    }

    @Test
    void parsesArabicRadius() {
        assertThat(parser.parse("مطعم خلال 5 كم").radiusMetres()).isEqualTo(5000);
        assertThat(parser.parse("مطعم 7 كم").radiusMetres()).isEqualTo(7000);
    }

    @Test
    void parsesExplicitCoordinates() {
        SearchIntent intent = parser.parse("pharmacy near 24.7136,46.6753");

        assertThat(intent.categories()).contains(OfferCategory.HEALTH);
        assertThat(intent.latitude()).isEqualTo(24.7136);
        assertThat(intent.longitude()).isEqualTo(46.6753);
        assertThat(intent.keywords()).isEqualTo("pharmacy");
    }

    @Test
    void parsesEnglishCityAndBudgetWithCurrency() {
        SearchIntent intent = parser.parse("groceries in Jeddah under SAR 100");

        assertThat(intent.categories()).contains(OfferCategory.GROCERY);
        assertThat(intent.maxPrice()).isEqualByComparingTo("100");
        assertThat(intent.latitude()).isEqualTo(21.4858);
        assertThat(intent.longitude()).isEqualTo(39.1925);
        assertThat(intent.keywords()).isEqualTo("groceries");
    }

    @Test
    void dropsTrailingCurrencyFromKeywords() {
        SearchIntent english = parser.parse("coffee under 50 riyals in Riyadh");
        assertThat(english.keywords()).isEqualTo("coffee");
        assertThat(english.maxPrice()).isEqualByComparingTo("50");

        SearchIntent arabic = parser.parse("قهوة أقل من 50 ريال في الرياض");
        assertThat(arabic.keywords()).isEqualTo("قهوة");
        assertThat(arabic.maxPrice()).isEqualByComparingTo("50");
    }

    @Test
    void dropsStopwordsFromKeywords() {
        SearchIntent intent = parser.parse("the best coffee deals for me in Riyadh");

        assertThat(intent.categories()).contains(OfferCategory.DINING);
        assertThat(intent.keywords()).isEqualTo("coffee");
    }

    @Test
    void blankAndNullReturnEmptyIntent() {
        SearchIntent blank = parser.parse("   ");
        assertThat(blank.categories()).isEmpty();
        assertThat(blank.keywords()).isNull();
        assertThat(blank.latitude()).isNull();

        SearchIntent nullText = parser.parse(null);
        assertThat(nullText.categories()).isEmpty();
        assertThat(nullText.keywords()).isNull();
        assertThat(nullText.latitude()).isNull();
    }
}
