package com.okta.developer.gateway.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.gateway.IntegrationTest;
import com.okta.developer.gateway.domain.AppCard;
import com.okta.developer.gateway.repository.AppCardRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.r2dbc.core.DatabaseClient;

/**
 * Exercises the cover-image changelogs against the real PostgreSQL container: the enlargement
 * changeset must round-trip values larger than the original varchar(255) and its rollback must stay
 * executable after uploads, and the seed rollback must clear only the value it seeded so an
 * admin-uploaded cover survives.
 */
@IntegrationTest
class AppCardCoverChangelogIT {

    private static final String ENLARGE_CHANGELOG = "config/liquibase/changelog/20261130130000_enlarge_app_card_image_urls.xml";
    private static final String SEED_CHANGELOG = "config/liquibase/changelog/20261130131000_seed_default_app_card_covers.xml";
    private static final String BLOG_COVER = "/content/images/landing-blog-cover.svg";
    private static final String STORE_COVER = "/content/images/landing-store-cover.svg";

    @Autowired
    private AppCardRepository appCardRepository;

    @Autowired
    private DatabaseClient databaseClient;

    @Autowired
    private LiquibaseProperties liquibaseProperties;

    private final List<Liquibase> openedLiquibaseInstances = new ArrayList<>();

    private DataSource liquibaseDataSource() {
        return new DriverManagerDataSource(
            liquibaseProperties.getUrl(),
            liquibaseProperties.getUser(),
            liquibaseProperties.getPassword()
        );
    }

    private Liquibase liquibaseFor(String changelog) throws Exception {
        Liquibase liquibase = new Liquibase(
            changelog,
            new ClassLoaderResourceAccessor(),
            new JdbcConnection(liquibaseDataSource().getConnection())
        );
        // The standalone changelog is not loaded through master.xml, so the property it references
        // must be supplied explicitly; master.xml declares the same postgresql mapping.
        liquibase.setChangeLogParameter("clobType", "clob");
        openedLiquibaseInstances.add(liquibase);
        return liquibase;
    }

    private AppCard cardWithServiceKey(String serviceKey) {
        return appCardRepository.findAll().filter(card -> serviceKey.equals(card.getServiceKey())).blockFirst();
    }

    private void setCoverImageUrl(String serviceKey, String coverImageUrl) {
        AppCard card = cardWithServiceKey(serviceKey);
        card.setCoverImageUrl(coverImageUrl);
        appCardRepository.save(card).block();
    }

    private Map<String, Object> coverImageUrlColumn() {
        return databaseClient
            .sql(
                "SELECT data_type, character_maximum_length FROM information_schema.columns " +
                "WHERE table_name = 'app_card' AND column_name = 'cover_image_url'"
            )
            .fetch()
            .one()
            .block();
    }

    private Integer coverImageUrlMaxLength() {
        Object maxLength = coverImageUrlColumn().get("character_maximum_length");
        return maxLength == null ? null : ((Number) maxLength).intValue();
    }

    @AfterEach
    void restoreSeedState() throws Exception {
        try {
            liquibaseFor(ENLARGE_CHANGELOG).update(new Contexts());
            liquibaseFor(SEED_CHANGELOG).update(new Contexts());
            setCoverImageUrl("blog", BLOG_COVER);
            setCoverImageUrl("store", STORE_COVER);
        } finally {
            for (Liquibase liquibase : openedLiquibaseInstances) {
                liquibase.close();
            }
            openedLiquibaseInstances.clear();
        }
    }

    @Test
    void coverColumnAcceptsAndReturnsMoreThan255Characters() {
        String largeCover =
            "data:image/svg+xml;base64," +
            "A".repeat(200_000);

        setCoverImageUrl("blog", largeCover);

        assertThat(cardWithServiceKey("blog").getCoverImageUrl()).isEqualTo(largeCover);
        assertThat(coverImageUrlColumn().get("data_type")).isEqualTo("text");
    }

    @Test
    void enlargingChangelogRollsBackAfterClearingUploads() throws Exception {
        setCoverImageUrl("blog", "data:image/svg+xml;base64," + "B".repeat(10_000));
        assertThat(coverImageUrlMaxLength()).isNull();

        Liquibase enlarge = liquibaseFor(ENLARGE_CHANGELOG);
        enlarge.rollback(1, new Contexts(), new LabelExpression());

        assertThat(cardWithServiceKey("blog").getCoverImageUrl()).isNull();
        assertThat(coverImageUrlMaxLength()).isEqualTo(255);

        enlarge.update(new Contexts());
        assertThat(coverImageUrlColumn().get("data_type")).isEqualTo("text");
    }

    @Test
    void seedRollbackKeepsAnAdminUploadedCover() throws Exception {
        String adminUpload = "data:image/png;base64," + "C".repeat(2_000);
        setCoverImageUrl("blog", adminUpload);

        Liquibase seed = liquibaseFor(SEED_CHANGELOG);
        // Both seeded changesets are applied, so rolling back both proves the blog WHERE clause
        // does not match an admin-uploaded value.
        seed.rollback(2, new Contexts(), new LabelExpression());

        assertThat(cardWithServiceKey("blog").getCoverImageUrl()).isEqualTo(adminUpload);
        assertThat(cardWithServiceKey("store").getCoverImageUrl()).isNull();
    }
}
