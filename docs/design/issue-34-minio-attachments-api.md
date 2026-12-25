# Backend Design — Issue #34: MinIO Document Attachments (Upload / Download)

- **Issue:** #34
- **Implementation PR:** `features/Implementation_MinioAttachmentsApi` (cross-linked in PR body)
- **Spec Reference:** `docs/00-architecture.md#4` (MinIO), `docs/04-api-conventions.md#3`
  (`POST /files/upload`, `GET /files/{id}/download`)

Users attach supporting evidence (scanned supplier invoices, delivery receipts, signed PO PDFs,
customer POs) to any business document. File bytes live in **MinIO**; metadata lives in
PostgreSQL (`document_attachments`, Flyway `V15__init_attachments.sql`).

## 1. Endpoints

### 1.1 `POST /api/v1/files/upload` (multipart/form-data)

| Field | Type | Rules |
| --- | --- | --- |
| `file` | file part | required, non-empty, ≤ `app.storage.max-file-size-bytes` (default **10 MB**) |
| `entityType` | text | required, one of `PO, PR, GRN, SO, DO, INVOICE, BILL, PAYMENT, ADJUSTMENT, TRANSFER, CUSTOMER, SUPPLIER, PRODUCT, EMPLOYEE, LEAVE_REQUEST, PAYROLL_RUN, JOURNAL_ENTRY, OTHER` |
| `entityId` | text (UUID) | required unless `entityType=OTHER` |

- Allowed extensions (case-insensitive): `pdf, png, jpg, jpeg, xlsx, xls, docx` (validated against
  both the filename extension and a sniffed content type; an executable/HTML/SVG payload is
  rejected).
- RBAC: authenticated user with `shared:file:upload` — **every seeded role** has it (new permission
  added to the permission matrix so no role loses access), and the endpoint further requires
  `isAuthenticated()`; ADMIN and all operational roles pass.
- Success `201 Created`:

```json
{
  "success": true,
  "data": {
    "id": "9f2e…",
    "entityType": "PO",
    "entityId": "8b1c…",
    "fileName": "supplier-invoice-001.pdf",
    "contentType": "application/pdf",
    "sizeBytes": 184230,
    "checksumSha256": "3f5a…",
    "uploadedBy": "0a0e…",
    "createdAt": "2026-12-25T08:12:04Z",
    "downloadUrl": "/api/v1/files/9f2e…/download"
  },
  "message": "Created"
}
```

- Validation failures (`400 VALIDATION_ERROR`) carry `details[]` field issues:
  - missing/empty file → `{"field":"file","message":"A file is required"}`
  - disallowed extension → `{"field":"file","message":"File type '.exe' is not allowed"}`
  - oversized → `{"field":"file","message":"File exceeds the maximum allowed size of 10485760 bytes"}`
  - bad/blank `entityType` / non-UUID `entityId` → field issue on that field.
- Oversized upload is also caught by Spring's multipart limit so the error still maps to
  `VALIDATION_ERROR` rather than a 500.

### 1.2 `GET /api/v1/files/{id}/download`

- RBAC: `shared:file:read` (all seeded roles, same reasoning as upload).
- Streams the stored bytes with:

```http
HTTP/1.1 200 OK
Content-Type: application/pdf
Content-Disposition: attachment; filename="supplier-invoice-001.pdf"
Content-Length: 184230
X-Content-Type-Options: nosniff
```

- `404 RESOURCE_NOT_FOUND` when the attachment row does not exist **or** the object is missing
  from object storage (message states "Attachment file is missing from storage").

### 1.3 `GET /api/v1/files`

- Query params: `entityType` (optional), `entityId` (optional); returns
  `ApiResponse<List<AttachmentResponse>>` ordered newest first. Used by the Attachments tab of a
  document. RBAC: `shared:file:read`.

## 2. Data model — `V15__init_attachments.sql`

```sql
CREATE TABLE document_attachments (
    id               UUID         PRIMARY KEY,
    entity_type      VARCHAR(32)  NOT NULL,
    entity_id        UUID         NOT NULL,
    file_name        VARCHAR(255) NOT NULL,
    content_type     VARCHAR(128) NOT NULL,
    size_bytes       BIGINT       NOT NULL,
    storage_bucket   VARCHAR(64)  NOT NULL,
    storage_key      VARCHAR(512) NOT NULL,
    checksum_sha256  VARCHAR(64)  NOT NULL,
    uploaded_by      UUID,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by       UUID,
    updated_by       UUID,
    CONSTRAINT uq_document_attachments_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_document_attachments_size CHECK (size_bytes > 0)
);
CREATE INDEX idx_document_attachments_entity ON document_attachments (entity_type, entity_id);
CREATE INDEX idx_document_attachments_created ON document_attachments (created_at DESC);
```

- `storage_key` = `{entityType}/{entityId}/{attachmentId}/{sanitizedFileName}` — unique, never
  built from raw user input without sanitisation.
- No FK on `entity_id` (polymorphic reference across modules) and no FK on `uploaded_by`
  (consistent with existing audit columns).

## 3. Architecture & module boundary

```text
shared/storage/
├── FileStorage.java              # interface: put(key, bytes, contentType), get(key), remove(key), bucket()
├── StoredObject.java             # record(bucket, key, sizeBytes)
├── MinioFileStorage.java         # MinIO SDK adapter (io.minio:minio) — active when app.storage.type=minio
├── LocalFileStorage.java         # filesystem fallback under app.storage.local-dir — default/test/hermetic dev
└── StorageProperties.java        # @ConfigurationProperties("app.storage")
modules/... shared attachment API:
├── shared/files or modules/files/  (document attachments module)
│   ├── api/FileAttachmentController.java + dto/AttachmentDtos.java
│   ├── application/FileAttachmentService.java  (@Transactional, whitelist + size checks, checksum)
│   ├── domain/DocumentAttachment.java (JPA @Entity -> document_attachments)
│   └── infrastructure/DocumentAttachmentRepository.java
```

- **Configuration:** `app.storage.type` (`minio` | `local`, env `STORAGE_TYPE`, default `local`),
  `app.storage.minio.endpoint` (`MINIO_ENDPOINT`), `access-key` (`MINIO_ROOT_USER`),
  `secret-key` (`MINIO_ROOT_PASSWORD`), `bucket` (`MINIO_BUCKET`, default `gnurt-erp-files`),
  `app.storage.local-dir` (`STORAGE_LOCAL_DIR`, default `${java.io.tmpdir}/gnurt-erp-files`),
  `app.storage.max-file-size-bytes` (default 10485760).
- The bucket is created on first write if absent (`makeBucket` when missing).
- **Why a fallback store:** CI and unit tests run without a MinIO daemon
  (Testcontainers only provisions PostgreSQL), so the storage contract is abstracted behind
  `FileStorage`. Docker-compose MinIO (already in `infra/docker-compose.yml`) is used whenever
  `STORAGE_TYPE=minio`. Both adapters implement the same contract; the MinIO adapter is the
  production path and is documented with the exact env vars in the module README section.
- Cross-module: the attachments module never imports another module's entities; it stores a
  generic `(entity_type, entity_id)` reference, matching `accounting`/`inventory` generic
  reference rules.

## 4. Security

- Downloads set `X-Content-Type-Options: nosniff`; the `Content-Type` served is the validated
  whitelist type, never an arbitrary value supplied by the client.
- File names are sanitised for path traversal (`..`, `/`, `\`, control chars) before being used
  in the storage key; the original display name is escaped in `Content-Disposition` (RFC 5987
  `filename*=UTF-8''…`).
- Checksum (`SHA-256`) is stored to detect later corruption/duplication.

## 5. Acceptance Tests (`FileAttachmentTest`)

- Upload a valid PDF to `POST /api/v1/files/upload` (entityType `PO`) → `201`, metadata persisted;
  then `GET /api/v1/files/{id}/download` returns the exact same bytes and `application/pdf`.
- Upload a `.exe` → `400 VALIDATION_ERROR` with a `file` field issue.
- Upload an oversized payload (configured limit lowered in the test profile or a >limit body) →
  `400 VALIDATION_ERROR`.
- Unknown attachment id → `404 RESOURCE_NOT_FOUND`.
- Listing `GET /api/v1/files?entityType=PO&entityId=…` returns the uploaded attachment.
- Unauthenticated upload/download → `401`.
- Flyway `V15` applies cleanly from an empty database (covered by every `@SpringBootTest`).
