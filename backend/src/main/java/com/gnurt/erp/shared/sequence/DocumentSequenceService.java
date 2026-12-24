package com.gnurt.erp.shared.sequence;

import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Objects;

/**
 * Allocates gap-safe, human readable document numbers (e.g. {@code PO-2026-00001}).
 *
 * <p>Implementation: the counter row in {@code document_sequences} is locked with
 * {@code SELECT ... FOR UPDATE} inside the caller's transaction, so concurrent
 * requests are serialised and every number is handed out exactly once
 * (docs/02-business-flows.md §4, AGENTS.md §3).</p>
 */
@Service
public class DocumentSequenceService {

    private final DocumentSequenceRepository repository;

    public DocumentSequenceService(DocumentSequenceRepository repository) {
        this.repository = repository;
    }

    /** Allocates the next number for the current UTC calendar year. */
    @Transactional
    public String nextNumber(DocumentType documentType) {
        Objects.requireNonNull(documentType, "documentType must not be null");
        return nextNumber(documentType, Instant.now().atZone(ZoneOffset.UTC).getYear());
    }

    /** Allocates the next number for an explicit fiscal year. */
    @Transactional
    public String nextNumber(DocumentType documentType, int fiscalYear) {
        Objects.requireNonNull(documentType, "documentType must not be null");
        return nextNumber(documentType.name(), documentType.prefix(), fiscalYear);
    }

    /**
     * Allocates the next number for a custom (module owned) document type.
     *
     * @param docType    stable key, unique per counter row
     * @param prefix     printed prefix, e.g. {@code PO}
     * @param fiscalYear calendar year printed inside the number
     * @return formatted number such as {@code PO-2026-00001}
     */
    @Transactional
    public String nextNumber(String docType, String prefix, int fiscalYear) {
        if (docType == null || docType.isBlank()) {
            throw new IllegalArgumentException("docType must not be blank");
        }
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("prefix must not be blank");
        }

        repository.insertIfAbsent(docType, prefix, fiscalYear);

        DocumentSequence sequence = repository.findForUpdate(docType, fiscalYear)
                .orElseThrow(() -> new AppException(
                        ErrorCode.INTERNAL_ERROR,
                        "Document sequence for " + docType + "/" + fiscalYear + " could not be initialised"));

        long allocated = sequence.consumeNext();
        return format(sequence.getPrefix(), fiscalYear, allocated);
    }

    static String format(String prefix, int fiscalYear, long value) {
        return "%s-%d-%05d".formatted(prefix, fiscalYear, value);
    }
}
