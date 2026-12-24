package com.gnurt.erp.shared.web;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageResponseTest {

    @Test
    void mapsSpringPageMetadataIntoContractShape() {
        Page<String> page = new PageImpl<>(List.of("SO-2026-00001", "SO-2026-00002"), PageRequest.of(0, 20), 42);

        PageResponse<String> response = PageResponse.of(page);

        assertThat(response.items()).containsExactly("SO-2026-00001", "SO-2026-00002");
        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(20);
        assertThat(response.totalElements()).isEqualTo(42);
        assertThat(response.totalPages()).isEqualTo(3);
    }
}
