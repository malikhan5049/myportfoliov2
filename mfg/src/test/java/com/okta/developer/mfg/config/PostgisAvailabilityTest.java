package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

/**
 * Proves the test database really is PostGIS, not plain PostgreSQL: the spatial type and
 * functions Plan 2's radius search depends on are queried directly.
 */
@IntegrationTest
class PostgisAvailabilityTest {

  @Autowired
  private DatabaseClient databaseClient;

  @Test
  void postgisExtensionIsInstalled() {
    String version = databaseClient.sql("select postgis_version()").map((row, metadata) -> row.get(0, String.class)).one().block();

    assertThat(version).isNotBlank();
  }

  @Test
  void geographyTypeIsAvailable() {
    Integer srid = databaseClient
      .sql("select srid from spatial_ref_sys where srid = 4326")
      .map((row, metadata) -> row.get(0, Integer.class))
      .one()
      .block();

    assertThat(srid).isEqualTo(4326);
  }
}
