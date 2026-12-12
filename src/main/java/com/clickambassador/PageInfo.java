package com.clickambassador;

/**
 * Where a page sits in its list. Lists paged by offset fill {@code limit} and {@code offset} with either {@code
 * total} or {@code hasMore}; lists paged by number fill {@code page}, {@code pageSize} and {@code hasMore}. The
 * others are null.
 */
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record PageInfo(Long limit, Long offset, Long total, Boolean hasMore, Long page, Long pageSize) {}
