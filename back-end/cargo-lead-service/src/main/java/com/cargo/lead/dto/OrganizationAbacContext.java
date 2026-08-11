package com.cargo.lead.dto;
import java.util.List;
public record OrganizationAbacContext(Long organizationId, List<Long> ancestorOrganizationIds, List<Long> descendantOrganizationIds, List<Long> tenantOrganizationIds) { }
