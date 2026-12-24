# gnurt-erp — Backend (Java 21 / Spring Boot 3)

Modular Monolith backend for **Gnurt Distribution Co., Ltd.** See `docs/00-architecture.md`
and `AGENTS.md` for the engineering contract.

## Prerequisites

- JDK 21+ (the project compiles with `--release 21`)
- Docker Desktop (local infrastructure + Testcontainers integration tests)
- No global Maven install needed — use the bundled wrapper `./mvnw`

## 1. Start local infrastructure

```bash
docker compose -f ../infra/docker-compose.yml up -d
```

This starts PostgreSQL 16 (`:5432`), Redis 7 (`:6379`) and MinIO (`:9000` / console `:9001`).

## 2. Configure environment

The application reads connection settings from environment variables (defaults target the
local compose stack):

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/gnurt_erp` | PostgreSQL JDBC URL |
| `DB_USERNAME` | `gnurt` | Database user |
| `DB_PASSWORD` | *(empty)* | Database password — required at runtime (see `infra/.env.example`) |
| `SERVER_PORT` | `8080` | HTTP port |

## 3. Run

```bash
./mvnw spring-boot:run
```

| URL | Description |
| --- | --- |
| `http://localhost:8080/actuator/health` | Health probe (public) |
| `http://localhost:8080/swagger-ui.html` | OpenAPI / Swagger UI (public) |
| `http://localhost:8080/v3/api-docs` | OpenAPI JSON |

Flyway owns the schema (`spring.jpa.hibernate.ddl-auto=validate`), so the app fails fast if
entities drift from migrations.

## 4. Test

```bash
./mvnw test
```

Integration tests spin up PostgreSQL 16 through Testcontainers (`PostgresTestSupport`),
run Flyway migrations from an empty database and verify:

- `DocumentSequenceService` produces gap-safe numbers (`PO-2026-00001`) and is concurrency-safe.
- `GlobalExceptionHandler` renders the standard `ApiResponse` error envelope.
- `/actuator/health` and `/v3/api-docs` are public; protected endpoints return a `401`
  envelope.

## 5. Package structure

```text
com.gnurt.erp
├── GnurtErpApplication.java
└── shared/
    ├── config/       SecurityConfig, OpenApiConfig, JpaAuditingConfig, JSON 401/403 handlers
    ├── domain/       BaseEntity (UUID pk), AuditableEntity (created/updated by+at)
    ├── exception/    AppException, ErrorCode
    ├── sequence/     DocumentSequence, DocumentSequenceService, DocumentType
    └── web/          ApiResponse, ApiError, PageResponse, TraceIdFilter, GlobalExceptionHandler
```

Business modules (`identity`, `masterdata`, `inventory`, `purchasing`, `sales`, `accounting`,
`hrm`, `reporting`) are added in later phases under `com.gnurt.erp.modules.*` using the
`api / application / domain / infrastructure` layering.
