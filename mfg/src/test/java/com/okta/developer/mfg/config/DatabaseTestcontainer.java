package com.okta.developer.mfg.config;

import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class DatabaseTestcontainer {

    // PostGIS is a drop-in PostgreSQL replacement for Testcontainers, but it must say so:
    // the guard refuses an image whose name does not match without this declaration.
    private static final PostgreSQLContainer DATABASE_CONTAINER = new PostgreSQLContainer(
        DockerImageName.parse("postgis/postgis:18-3.6").asCompatibleSubstituteFor("postgres")
    )
        .withDatabaseName("mfg")

        .withLogConsumer(new Slf4jLogConsumer(LoggerFactory.getLogger(DatabaseTestcontainer.class)))
        .withReuse(true);

    @Bean
    @ServiceConnection
    PostgreSQLContainer databaseContainer() {
        return DATABASE_CONTAINER;
    }

    @Bean
    DynamicPropertyRegistrar databaseProperties(PostgreSQLContainer databaseContainer) {
        return registry -> {
            registry.add("spring.liquibase.url", databaseContainer::getJdbcUrl);
            registry.add("spring.liquibase.user", databaseContainer::getUsername);
            registry.add("spring.liquibase.password", databaseContainer::getPassword);
        };
    }
}
