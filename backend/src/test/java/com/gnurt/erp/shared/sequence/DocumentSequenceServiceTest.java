package com.gnurt.erp.shared.sequence;

import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class DocumentSequenceServiceTest extends PostgresTestSupport {

    @Autowired
    private DocumentSequenceService documentSequenceService;

    @Test
    void allocationsAreSequentialAndZeroPadded() {
        String first = documentSequenceService.nextNumber(DocumentType.PURCHASE_ORDER, 2030);
        String second = documentSequenceService.nextNumber(DocumentType.PURCHASE_ORDER, 2030);
        String third = documentSequenceService.nextNumber(DocumentType.PURCHASE_ORDER, 2030);

        assertThat(first).isEqualTo("PO-2030-00001");
        assertThat(second).isEqualTo("PO-2030-00002");
        assertThat(third).isEqualTo("PO-2030-00003");
    }

    @Test
    void countersAreIndependentPerDocumentTypeAndYear() {
        String po2029 = documentSequenceService.nextNumber(DocumentType.PURCHASE_ORDER, 2029);
        String so2029 = documentSequenceService.nextNumber(DocumentType.SALES_ORDER, 2029);
        String po2031 = documentSequenceService.nextNumber(DocumentType.PURCHASE_ORDER, 2031);

        assertThat(po2029).isEqualTo("PO-2029-00001");
        assertThat(so2029).isEqualTo("SO-2029-00001");
        assertThat(po2031).isEqualTo("PO-2031-00001");
    }

    @Test
    void concurrentAllocationsNeverDuplicateOrSkipNumbers() throws Exception {
        int threads = 8;
        int perThread = 5;
        int total = threads * perThread;
        int year = 2028;

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<String> allocated = Collections.synchronizedList(new ArrayList<>());
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    startGate.await(10, TimeUnit.SECONDS);
                    for (int j = 0; j < perThread; j++) {
                        allocated.add(documentSequenceService.nextNumber(DocumentType.GOODS_RECEIPT_NOTE, year));
                    }
                } catch (Throwable t) {
                    failures.add(t);
                }
            });
        }

        startGate.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        assertThat(failures).isEmpty();
        assertThat(allocated).hasSize(total);

        Set<String> unique = new HashSet<>(allocated);
        assertThat(unique).hasSize(total);

        Set<String> expected = new HashSet<>();
        for (int i = 1; i <= total; i++) {
            expected.add("GRN-%d-%05d".formatted(year, i));
        }
        assertThat(unique).isEqualTo(expected);
    }
}
