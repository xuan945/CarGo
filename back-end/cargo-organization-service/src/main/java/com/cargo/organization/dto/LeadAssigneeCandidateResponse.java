package com.cargo.organization.dto;

/** 线索分配器可选择的组织成员资料。 */
public record LeadAssigneeCandidateResponse(
        long userId,
        long organizationId,
        String organizationName,
        String username,
        String fullName
) { }
