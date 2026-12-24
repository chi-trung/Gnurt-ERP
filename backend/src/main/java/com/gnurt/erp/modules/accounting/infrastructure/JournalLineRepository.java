package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.JournalLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface JournalLineRepository extends JpaRepository<JournalLine, UUID> {

    @Query("""
            select l.accountId, sum(l.debit), sum(l.credit)
            from JournalLine l
            where l.entry.status = com.gnurt.erp.modules.accounting.domain.JournalEntryStatus.POSTED
            group by l.accountId
            """)
    List<Object[]> trialBalanceSums();

    @Query("""
            select l.accountId, sum(l.debit), sum(l.credit)
            from JournalLine l
            where l.entry.status = com.gnurt.erp.modules.accounting.domain.JournalEntryStatus.POSTED
              and l.entry.postingDate between :fromDate and :toDate
            group by l.accountId
            """)
    List<Object[]> sumsBetween(@org.springframework.data.repository.query.Param("fromDate") java.time.LocalDate fromDate,
                               @org.springframework.data.repository.query.Param("toDate") java.time.LocalDate toDate);

    @Query("""
            select l from JournalLine l join fetch l.entry e
            where e.status = com.gnurt.erp.modules.accounting.domain.JournalEntryStatus.POSTED
            order by e.postingDate asc, e.entryNo asc, l.id asc
            """)
    List<JournalLine> findPostedLinesChronologically();
}
