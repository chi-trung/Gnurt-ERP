package com.gnurt.erp.modules.reporting.application;

import com.gnurt.erp.modules.reporting.api.dto.TraceabilityDtos.TraceabilityEdgeDto;
import com.gnurt.erp.modules.reporting.api.dto.TraceabilityDtos.TraceabilityGraphDto;
import com.gnurt.erp.modules.reporting.api.dto.TraceabilityDtos.TraceabilityNodeDto;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository.BillLinks;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository.DoLinks;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository.GrnLinks;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository.InvoiceLinks;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository.Node;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository.PoLinks;
import com.gnurt.erp.modules.reporting.infrastructure.TraceabilityQueryRepository.SoLinks;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * End-to-end document traceability graph (issue #110, docs/design/issue-110-traceability-graph.md).
 * Traces upstream and downstream documents across the P2P and O2C chains from read-only SQL.
 */
@Service
public class TraceabilityService {

    private static final Set<String> P2P_TYPES = Set.of("PR", "PO", "GRN", "BILL");
    private static final Set<String> O2C_TYPES = Set.of("QT", "SO", "DO", "INVOICE", "RETURN");

    private final TraceabilityQueryRepository repository;

    public TraceabilityService(TraceabilityQueryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public TraceabilityGraphDto graph(String entityTypeRaw, UUID entityId) {
        if (entityTypeRaw == null || entityTypeRaw.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "entityType is required",
                    List.of(new AppException.FieldIssue("entityType", "entityType is required")));
        }
        if (entityId == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "entityId is required",
                    List.of(new AppException.FieldIssue("entityId", "entityId is required")));
        }
        String rootType = entityTypeRaw.trim().toUpperCase(Locale.ROOT);
        if (!P2P_TYPES.contains(rootType) && !O2C_TYPES.contains(rootType)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unsupported entityType " + entityTypeRaw,
                    List.of(new AppException.FieldIssue("entityType",
                            "Must be one of " + Arrays.toString(
                                    new String[]{"PR", "PO", "GRN", "BILL", "QT", "SO", "DO", "INVOICE", "RETURN"}))));
        }

        Collector collector = new Collector();
        if (P2P_TYPES.contains(rootType)) {
            collectProcurement(collector, rootType, entityId);
        } else {
            collectSales(collector, rootType, entityId);
        }

        List<TraceabilityNodeDto> nodes = collector.nodes.values().stream()
                .sorted(java.util.Comparator.comparingInt((Node n) -> stage(n.entityType()))
                        .thenComparing(Node::date, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                        .thenComparing(Node::docNo, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .map(n -> new TraceabilityNodeDto(n.id(), n.entityType(), n.docNo(), n.date(), n.status(),
                        n.amount(), n.route()))
                .toList();
        List<TraceabilityEdgeDto> edges = collector.edges.stream()
                .map(e -> new TraceabilityEdgeDto(e.fromId(), e.toId(), e.relation()))
                .toList();
        return new TraceabilityGraphDto(rootType, entityId, nodes, edges);
    }

    // ---------------------------------------------------------------- P2P chain

    private void collectProcurement(Collector c, String rootType, UUID rootId) {
        UUID prId = null;
        UUID poId = null;
        UUID grnId = null;
        UUID billId = null;
        switch (rootType) {
            case "PR" -> prId = rootId;
            case "PO" -> poId = rootId;
            case "GRN" -> grnId = rootId;
            case "BILL" -> billId = rootId;
            default -> {
            }
        }

        if (billId != null) {
            BillLinks links = require(repository.billLinks(billId), "Supplier bill", billId);
            poId = links.poId();
            grnId = links.grnId();
        }
        if (grnId != null) {
            Optional<GrnLinks> links = repository.grnLinks(grnId);
            if (links.isEmpty()) {
                throw notFound("Goods receipt note", grnId);
            }
            if (poId == null) {
                poId = links.get().poId();
            }
        }
        if (poId != null) {
            Optional<PoLinks> links = repository.poLinks(poId);
            if (links.isEmpty()) {
                throw notFound("Purchase order", poId);
            }
            if (prId == null) {
                prId = links.get().prId();
            }
        }
        if (prId != null && poId == null && billId == null && grnId == null) {
            // root is a PR: make sure it exists
            Node prNode = require(repository.pr(prId), "Purchase requisition", prId);
            c.node(prNode);
        }

        if (prId != null) {
            repository.pr(prId).ifPresent(c::node);
        }

        List<Node> pos;
        if (poId != null) {
            Node poNode = require(repository.po(poId), "Purchase order", poId);
            c.node(poNode);
            if (prId != null) {
                c.edge(prId, poId, "CONVERTED_TO");
            }
            pos = List.of(poNode);
        } else if (prId != null) {
            pos = repository.posByPr(prId);
            for (Node po : pos) {
                c.node(po);
                c.edge(prId, po.id(), "CONVERTED_TO");
            }
        } else {
            pos = List.of();
        }

        for (Node po : pos) {
            for (Node grn : repository.grnsByPo(po.id())) {
                c.node(grn);
                c.edge(po.id(), grn.id(), "RECEIVED_BY");
                for (Node journal : repository.journalsBySource("GRN", grn.id())) {
                    c.node(journal);
                    c.edge(grn.id(), journal.id(), "POSTED_TO");
                }
            }
            for (Node bill : repository.billsByPo(po.id())) {
                c.node(bill);
                UUID billGrn = repository.billLinks(bill.id()).map(BillLinks::grnId).orElse(null);
                UUID source = billGrn != null && c.nodes.containsKey(billGrn) ? billGrn : po.id();
                c.edge(source, bill.id(), "BILLED_BY");
                for (Node payment : repository.paymentsByTarget("SUPPLIER_BILL", bill.id())) {
                    c.node(payment);
                    c.edge(bill.id(), payment.id(), "PAID_BY");
                    for (Node journal : repository.journalsBySource("SUPPLIER_PAYMENT", payment.id())) {
                        c.node(journal);
                        c.edge(payment.id(), journal.id(), "POSTED_TO");
                    }
                }
                for (Node journal : repository.journalsBySource("BILL", bill.id())) {
                    c.node(journal);
                    c.edge(bill.id(), journal.id(), "POSTED_TO");
                }
            }
        }

        // when the root is a bill, also make sure it is present even without PO (standalone bill)
        if (billId != null && !c.nodes.containsKey(billId)) {
            repository.bill(billId).ifPresent(c::node);
        }
        if (grnId != null && !c.nodes.containsKey(grnId)) {
            repository.grn(grnId).ifPresent(c::node);
        }
    }

    // ---------------------------------------------------------------- O2C chain

    private void collectSales(Collector c, String rootType, UUID rootId) {
        UUID qtId = null;
        UUID soId = null;
        UUID doId = null;
        UUID invoiceId = null;
        UUID returnId = null;
        switch (rootType) {
            case "QT" -> qtId = rootId;
            case "SO" -> soId = rootId;
            case "DO" -> doId = rootId;
            case "INVOICE" -> invoiceId = rootId;
            case "RETURN" -> returnId = rootId;
            default -> {
            }
        }

        if (returnId != null) {
            Node ret = require(repository.salesReturn(returnId), "Sales return", returnId);
            c.node(ret);
            doId = doId != null ? doId : repository.returnDoId(returnId).orElse(null);
        }
        if (invoiceId != null) {
            InvoiceLinks links = require(repository.invoiceLinks(invoiceId), "Sales invoice", invoiceId);
            soId = links.soId();
            doId = doId != null ? doId : links.doId();
        }
        if (doId != null) {
            DoLinks links = require(repository.deliveryOrderLinks(doId), "Delivery order", doId);
            if (soId == null) {
                soId = links.soId();
            }
        }
        if (soId != null) {
            Optional<SoLinks> links = repository.salesOrderLinks(soId);
            if (links.isEmpty()) {
                throw notFound("Sales order", soId);
            }
            if (qtId == null) {
                qtId = links.get().qtId();
            }
        }
        if (qtId != null) {
            Node qt = require(repository.quotation(qtId), "Quotation", qtId);
            c.node(qt);
        }

        List<Node> salesOrders;
        if (soId != null) {
            Node so = require(repository.salesOrder(soId), "Sales order", soId);
            c.node(so);
            if (qtId != null) {
                c.edge(qtId, soId, "CONVERTED_TO");
            }
            salesOrders = List.of(so);
        } else if (qtId != null) {
            salesOrders = repository.salesOrdersByQuotation(qtId);
            for (Node so : salesOrders) {
                c.node(so);
                c.edge(qtId, so.id(), "CONVERTED_TO");
            }
        } else {
            salesOrders = List.of();
        }

        for (Node so : salesOrders) {
            for (Node delivery : repository.deliveryOrdersBySo(so.id())) {
                c.node(delivery);
                c.edge(so.id(), delivery.id(), "DELIVERED_BY");
                for (Node journal : repository.journalsBySource("DO", delivery.id())) {
                    c.node(journal);
                    c.edge(delivery.id(), journal.id(), "POSTED_TO");
                }
            }
            for (Node invoice : repository.invoicesBySo(so.id())) {
                addInvoice(c, invoice, so.id());
            }
        }

        if (doId != null) {
            for (Node invoice : repository.invoicesByDo(doId)) {
                addInvoice(c, invoice, null);
            }
            for (Node ret : repository.returnsByDo(doId)) {
                addReturn(c, ret, doId);
            }
        }
        if (invoiceId != null) {
            Node invoice = require(repository.invoice(invoiceId), "Sales invoice", invoiceId);
            addInvoice(c, invoice, soId);
            if (invoiceId.equals(invoice.id())) {
                InvoiceLinks links = repository.invoiceLinks(invoiceId).orElse(null);
                if (links != null && links.doId() != null) {
                    for (Node ret : repository.returnsByDo(links.doId())) {
                        addReturn(c, ret, links.doId());
                    }
                }
            }
        }
        if (returnId != null) {
            if (!c.nodes.containsKey(returnId)) {
                repository.salesReturn(returnId).ifPresent(c::node);
            }
            Optional<UUID> parentDo = repository.returnDoId(returnId);
            if (parentDo.isPresent()) {
                c.edge(parentDo.get(), returnId, "RETURNED_BY");
            }
        }
    }

    private void addInvoice(Collector c, Node invoice, UUID fallbackSoId) {
        if (c.nodes.containsKey(invoice.id())) {
            return;
        }
        c.node(invoice);
        InvoiceLinks links = repository.invoiceLinks(invoice.id()).orElse(null);
        if (links != null && links.doId() != null && c.nodes.containsKey(links.doId())) {
            c.edge(links.doId(), invoice.id(), "INVOICED_BY");
        } else if (fallbackSoId != null) {
            c.edge(fallbackSoId, invoice.id(), "INVOICED_BY");
        }
        for (Node payment : repository.paymentsByTarget("SALES_INVOICE", invoice.id())) {
            c.node(payment);
            c.edge(invoice.id(), payment.id(), "PAID_BY");
            for (Node journal : repository.journalsBySource("CUSTOMER_RECEIPT", payment.id())) {
                c.node(journal);
                c.edge(payment.id(), journal.id(), "POSTED_TO");
            }
        }
        for (Node journal : repository.journalsBySource("INVOICE", invoice.id())) {
            c.node(journal);
            c.edge(invoice.id(), journal.id(), "POSTED_TO");
        }
    }

    private void addReturn(Collector c, Node ret, UUID doId) {
        if (c.nodes.containsKey(ret.id())) {
            return;
        }
        c.node(ret);
        c.edge(doId, ret.id(), "RETURNED_BY");
        for (Node journal : repository.journalsBySource("SALES_RETURN", ret.id())) {
            c.node(journal);
            c.edge(ret.id(), journal.id(), "POSTED_TO");
        }
    }

    // ---------------------------------------------------------------- helpers

    private int stage(String entityType) {
        return switch (entityType) {
            case "PR", "QT" -> 1;
            case "PO", "SO" -> 2;
            case "GRN", "DO" -> 3;
            case "BILL", "INVOICE" -> 4;
            case "PAYMENT", "RETURN" -> 5;
            case "JOURNAL" -> 6;
            default -> 9;
        };
    }

    private <T> T require(Optional<T> value, String label, UUID id) {
        return value.orElseThrow(() -> notFound(label, id));
    }

    private AppException notFound(String label, UUID id) {
        return new AppException(ErrorCode.RESOURCE_NOT_FOUND, label + " " + id + " was not found");
    }

    private static final class Collector {
        private final Map<UUID, Node> nodes = new LinkedHashMap<>();
        private final Set<Edge> edgeSet = new LinkedHashSet<>();
        private final List<Edge> edges = new ArrayList<>();

        void node(Node node) {
            nodes.putIfAbsent(node.id(), node);
        }

        void edge(UUID fromId, UUID toId, String relation) {
            Edge edge = new Edge(fromId, toId, relation);
            if (edgeSet.add(edge)) {
                edges.add(edge);
            }
        }
    }

    private record Edge(UUID fromId, UUID toId, String relation) {
    }
}
