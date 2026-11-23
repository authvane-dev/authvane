package com.company.brehon.controller;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class PageRequestsTest {

    @Test
    @DisplayName("fixedSort applies sort when request is unindexed/unsorted")
    void testFixedSortSuccess() {
        Pageable result = PageRequests.fixedSort(PageRequest.of(2, 10), Sort.by("name"));
        assertEquals(2, result.getPageNumber());
        assertEquals(10, result.getPageSize());
        assertEquals(Sort.by("name"), result.getSort());
    }

    @Test
    @DisplayName("fixedSort throws VALIDATION_FAILED when client passes sort")
    void testFixedSortThrowsWhenClientSorted() {
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                PageRequests.fixedSort(
                                        PageRequest.of(0, 10, Sort.by("email")), Sort.by("name")));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
        assertEquals("Sorting is not supported for this collection", ex.getMessage());
    }

    @Test
    @DisplayName("allowedSort passes allowed properties and throws on unallowed")
    void testAllowedSort() {
        Set<String> allowed = Set.of("email", "createdAt");

        Pageable ok = PageRequests.allowedSort(PageRequest.of(0, 10, Sort.by("email")), allowed);
        assertNotNull(ok);

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                PageRequests.allowedSort(
                                        PageRequest.of(0, 10, Sort.by("passwordHash")), allowed));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
        assertEquals("Unsupported sort property: passwordHash", ex.getMessage());
    }
}
