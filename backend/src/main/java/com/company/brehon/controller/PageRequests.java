package com.company.brehon.controller;

import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class PageRequests {

    private PageRequests() {}

    /** Rejects any client-supplied sort and applies the server-defined order. */
    public static Pageable fixedSort(Pageable pageable, Sort sort) {
        if (pageable.getSort().isSorted()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Sorting is not supported for this collection");
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }

    /** Accepts only the listed sort properties. */
    public static Pageable allowedSort(Pageable pageable, Set<String> allowedProperties) {
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedProperties.contains(order.getProperty())) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED,
                        "Unsupported sort property: " + order.getProperty());
            }
        }
        return pageable;
    }
}
