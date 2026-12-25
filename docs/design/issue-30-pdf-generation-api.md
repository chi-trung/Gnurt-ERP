# Backend Design — Issue #30: PDF Generation for PO, GRN, SO, DO and Sales Invoice

- **Issue:** #30
- **Implementation PR:** `features/Implementation_PdfGenerationApi` (cross-linked in PR body)
- **Spec Reference:** `docs/04-api-conventions.md#3` (`GET .../{id}/pdf`), `docs/00-architecture.md#2` (`reporting` = exports)

Every endpoint streams a print-ready PDF (`Content-Type: application/pdf`) rendered from **live
persisted document data** — never hardcoded numbers. Rendering uses **OpenHTMLtoPDF**
(`openhtmltopdf-pdfbox`) over an XHTML 1.0 + CSS 2.1 template, which gives crisp tables, page
headers/footers with page numbers, and proper UTF-8 (Vietnamese) text without a headless browser.

## 1. Endpoints

| Document | Method & Path | RBAC authority | Filename |
| --- | --- | --- | --- |
| Purchase Order | `GET /api/v1/purchasing/orders/{id}/pdf` | `purchasing:po:read` | `PO-2026-00001.pdf` |
| Goods Receipt Note | `GET /api/v1/inventory/grns/{id}/pdf` | `inventory:grn:write` | `GRN-2026-00001.pdf` |
| Delivery Order | `GET /api/v1/inventory/dos/{id}/pdf` | `inventory:do:write` | `DO-2026-00001.pdf` |
| Sales Order | `GET /api/v1/sales/orders/{id}/pdf` | `sales:order:read` | `SO-2026-00001.pdf` |
| Sales Invoice | `GET /api/v1/sales/invoices/{id}/pdf` | `sales:order:read` | `INV-2026-00001.pdf` |

Response headers:

```http
HTTP/1.1 200 OK
Content-Type: application/pdf
Content-Disposition: attachment; filename="PO-2026-00001.pdf"
Content-Length: 48213
```

Errors follow the standard envelope (`docs/04-api-conventions.md#1`):

- `404 RESOURCE_NOT_FOUND` — document id does not exist (message states the document type).
- `403 FORBIDDEN` — caller lacks the document's RBAC authority.
- `401 UNAUTHORIZED` — missing/expired JWT.

## 2. Layout (all five documents)

1. **Company header** from `company_settings` (name, tax code, address, email, phone).
2. **Document title + number + document date + status**, plus partner block
   (supplier for PO/GRN, customer for SO/DO/Invoice: name, code, tax code, address, phone).
3. **Line-item table** with tabular numerals (`text-align: right; font-variant-numeric: tabular-nums`):

   | Document | Columns |
   | --- | --- |
   | PO | #, SKU, Product, Ordered qty, Unit price, Disc %, Tax %, Line total |
   | GRN | #, SKU, Product, Received qty, Unit cost, Line total (`qty × unit_cost`) |
   | SO | #, SKU, Product, Ordered qty, Unit price, Disc %, Tax %, Line total |
   | DO | #, SKU, Product, Delivered qty, Unit cost, Line total (`qty × unit_cost`) |
   | Invoice | #, Description, Qty, Unit price, Disc %, Tax %, Line total |

4. **Totals block** (PO/SO/Invoice): Subtotal, Discount, VAT, **Grand total** — formatted with
   grouping separators and 2 decimals, using `company_settings.base_currency`.
   GRN/DO show total quantity and total cost value.
5. **Notes** (if present) and **signature blocks** (Prepared by / Approved by / Received by or
   Delivered by / Customer signature) with blank signature lines.

## 3. Number & text formatting

- All money math stays `BigDecimal` (`NUMERIC(19,4)`); display scale is 2 with
  `RoundingMode.HALF_UP` and `Locale.US` grouping (`1,234.50`). Quantities display up to 4
  decimals with trailing zeros trimmed.
- Dates render as `dd/MM/yyyy` (UTC).
- Template value binding is HTML-escaped to prevent markup injection from user-entered notes,
  product names or partner names.
- Fonts: bundled PDFBox standard fonts cannot render Vietnamese diacritics, so the renderer
  registers a Unicode-capable font when available on the classpath (`DejaVuSans`/`LiberationSans`)
  and falls back to `Helvetica`. The CSS declares the same family list so glyph fallback is
  automatic.

## 4. Architecture & module boundary

- `reporting` is the export owner per `docs/00-architecture.md` §3 ("reporting → all read tables
  through dedicated read-only query repos").
- `DocumentPdfService` (reporting/application) loads a `DocumentView` model through
  `reporting/infrastructure/DocumentPrintQueryRepository` (read-only `JdbcTemplate` SQL joining
  the document header, lines, partner and `company_settings`).
- `PdfRenderer` (reporting/infrastructure) turns the model + XHTML template into `byte[]` with
  OpenHTMLtoPDF (`PdfRendererBuilder`).
- `DocumentPdfController` (reporting/api) exposes the five routes above. No existing module's
  controller, entity or repository is touched, so no cross-module entity import occurs.
- A document is printable in any status (DRAFT included — draft copies are used internally);
  cancelled documents render with the status visibly printed.

## 5. Template assets

- `backend/src/main/resources/templates/pdf/document.html` — one Thymeleaf-free template rendered
  with a small string binder (no new template engine dependency).

## 6. Acceptance Tests (`DocumentPdfTest`)

- `GET /api/v1/purchasing/orders/{id}/pdf` returns `200`, `application/pdf`, a body starting
  with `%PDF-` and a `Content-Disposition` carrying the PO number; the same holds for GRN, SO,
  DO and the sales invoice.
- Unknown id returns `404 RESOURCE_NOT_FOUND` in the JSON error envelope.
- RBAC: `sales` user gets `403 FORBIDDEN` on the PO PDF; unauthenticated request gets `401`.
- The generated PDF for a >60-line document spans multiple pages (size grows and page count > 1
  verified via PDFBox `PDDocument.load`).
