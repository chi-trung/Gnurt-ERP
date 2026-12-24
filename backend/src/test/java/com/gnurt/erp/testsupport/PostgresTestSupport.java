package com.gnurt.erp.testsupport;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Shared Testcontainers PostgreSQL 16 instance for integration tests.
 *
 * <p>The container is a JVM-wide singleton (started once, stopped by Ryuk at JVM exit) so the
 * Spring test context cache never points at a container that a previous test class already
 * shut down.</p>
 */
public abstract class PostgresTestSupport {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("gnurt_erp_test")
            .withUsername("gnurt")
            .withPassword("gnurt");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
