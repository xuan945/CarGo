package com.cargo.lead.service;

import com.cargo.lead.dto.AssignLeadRequest;
import com.cargo.lead.dto.CreateLeadRequest;
import com.cargo.lead.dto.FollowLeadRequest;
import com.cargo.lead.dto.LeadDetailResponse;
import java.util.List;
import com.cargo.lead.dto.LeadPageResponse;
import com.cargo.lead.dto.LeadResponse;
import com.cargo.lead.token.AccessTokenVerifier;

/** 匿名创建和销售管理线索的业务接口。 */
public interface LeadService {
    LeadResponse create(CreateLeadRequest request);

    LeadPageResponse listManaged(AccessTokenVerifier.CurrentUser user, long requestedOrganizationId,
                                 String status, int page, int pageSize, String requestId,
                                 String clientIp, String userAgent);

    LeadDetailResponse detailManaged(AccessTokenVerifier.CurrentUser user, long id, String requestId,
                                     String clientIp, String userAgent);

    LeadDetailResponse assignManaged(AccessTokenVerifier.CurrentUser user, long id, String requestId,
                                     AssignLeadRequest request, String clientIp, String userAgent);

    LeadResponse followManaged(AccessTokenVerifier.CurrentUser user, long id, String requestId,
                               FollowLeadRequest request);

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
