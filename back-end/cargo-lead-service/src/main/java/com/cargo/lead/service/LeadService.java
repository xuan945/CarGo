package com.cargo.lead.service;

import com.cargo.lead.dto.AssignLeadRequest;
import com.cargo.lead.dto.CreateLeadRequest;
import com.cargo.lead.dto.FollowLeadRequest;
import com.cargo.lead.dto.LeadDetailResponse;
import com.cargo.lead.dto.LeadPageResponse;
import com.cargo.lead.dto.LeadResponse;

/** 匿名创建和销售管理线索的业务接口。 */
public interface LeadService {
    LeadResponse create(CreateLeadRequest request);

    long organizationId(long tenantId, long id);

    LeadDetailResponse detail(long tenantId, long viewerUserId, long id, boolean mayManageAnyLead);

    LeadPageResponse list(
            long tenantId,
            long viewerUserId,
            long organizationId,
            String status,
            int page,
            int pageSize,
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
            boolean mayManageAnyLead
    );
}
