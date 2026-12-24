package com.gnurt.erp.testsupport;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Shared Testcontainers PostgreSQL 16 instance for integration tests.
 * Subclasses inherit the static container and the ServiceConnection wiring.
 */
@Testcontainers
public abstract class PostgresTestSupport {

    @Container
    @ServiceConnection
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("gnurt_erp_test")
            .withUsername("gnurt")
            .withPassword("gnurt");
}
