package com.cargo.lead.service;

import com.cargo.lead.dto.AssignLeadRequest;
import com.cargo.lead.dto.CreateLeadRequest;
import com.cargo.lead.dto.FollowLeadRequest;
import com.cargo.lead.dto.LeadDetailResponse;
import java.util.List;
import com.cargo.lead.dto.LeadPageResponse;
import com.cargo.lead.dto.LeadResponse;

/** 匿名创建和销售管理线索的业务接口。 */
public interface LeadService {
    LeadResponse create(CreateLeadRequest request);

    long organizationId(long tenantId, long id);

    LeadDetailResponse detail(
            long tenantId,
            long viewerUserId,
            long id,
            String userField,
            Long scopedUserId,
            boolean mayManageAnyLead
    );

    LeadPageResponse list(
            long tenantId,
            long viewerUserId,
            List<Long> organizationIds,
            List<Long> userRestrictedOrganizationIds,
            String status,
            int page,
            int pageSize,
            String userField,
            Long scopedUserId,
            boolean mayManageAnyLead
    );

    LeadDetailResponse assign(
            long tenantId,
            long actorUserId,
            long id,
            String requestId,
            AssignLeadRequest request
    );

    LeadResponse follow(
            long tenantId,
            long actorUserId,
            long id,
            String requestId,
            FollowLeadRequest request,
            String userField,
            Long scopedUserId,
            boolean mayManageAnyLead
    );
}
