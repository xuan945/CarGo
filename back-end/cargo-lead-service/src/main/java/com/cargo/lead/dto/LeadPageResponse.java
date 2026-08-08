package com.cargo.lead.dto;

import java.util.List;

/** 线索分页响应 DTO。 */
public record LeadPageResponse(
        List<LeadDetailResponse> items,
        long total,
        int page,
        int pageSize
) { }
