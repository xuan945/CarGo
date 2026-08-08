package com.cargo.organization.service;

import com.cargo.organization.dto.AddMembershipRequest;
import com.cargo.organization.dto.BatchAddMembershipRequest;
import com.cargo.organization.dto.CreateOrganizationRequest;
import com.cargo.organization.dto.OrganizationMembershipResponse;
import com.cargo.organization.dto.OrganizationMembershipPageResponse;
import com.cargo.organization.dto.MoveOrganizationRequest;
import com.cargo.organization.dto.OrganizationTreeNode;
import com.cargo.organization.dto.OrganizationContextResponse;
import com.cargo.organization.dto.UpdateMembershipStatusRequest;
import com.cargo.organization.dto.UpdateOrganizationRequest;
import com.cargo.organization.dto.CreateTenantRequest;
import com.cargo.organization.dto.TenantProvisionResponse;
import com.cargo.organization.dto.TenantSummaryResponse;
import com.cargo.organization.dto.CreateTenantUserRequest;
import com.cargo.organization.dto.CreatedTenantUserResponse;
import com.cargo.organization.dto.TenantUserSummaryResponse;
import com.cargo.organization.dto.LeadAssigneeCandidateResponse;
import com.cargo.organization.entity.Organization;
import com.cargo.organization.token.CurrentUser;
import java.util.List;

/**
 * 组织管理业务接口。
 *
 * 定义组织树、组织创建、成员加入和成员角色更新的业务能力。
 */
public interface OrganizationService {
    /** 仅平台超级管理员可调用的租户开通编排。 */
    TenantProvisionResponse createTenant(CurrentUser currentUser, CreateTenantRequest request);
    List<TenantSummaryResponse> getTenants(CurrentUser currentUser);
    CreatedTenantUserResponse createTenantUser(CurrentUser currentUser, CreateTenantUserRequest request);
    List<TenantUserSummaryResponse> searchPlatformUsers(CurrentUser currentUser, String keyword);
    List<TenantUserSummaryResponse> getTenantUsers(CurrentUser currentUser, String keyword);
    List<LeadAssigneeCandidateResponse> getLeadAssigneeCandidates(CurrentUser currentUser, long organizationId);
    List<TenantUserSummaryResponse> searchAllUsers(CurrentUser currentUser, String keyword);
    void addUserToCurrentTenant(CurrentUser currentUser, long userId);
    List<OrganizationTreeNode> getTree(CurrentUser currentUser);
    List<OrganizationContextResponse> getMyContexts(CurrentUser currentUser);
    Organization createOrganization(CurrentUser currentUser, CreateOrganizationRequest request);
    OrganizationMembershipResponse addMembership(CurrentUser currentUser, long organizationId, AddMembershipRequest request);
    List<OrganizationMembershipResponse> addMemberships(CurrentUser currentUser, long organizationId, BatchAddMembershipRequest request);
    Organization updateOrganization(CurrentUser currentUser, long organizationId, UpdateOrganizationRequest request);
    OrganizationMembershipResponse updateMembershipStatus(CurrentUser currentUser, long membershipId, UpdateMembershipStatusRequest request);
    void removeMembership(CurrentUser currentUser, long membershipId);
    void deleteOrganization(CurrentUser currentUser, long organizationId, long version);
    Organization moveOrganization(CurrentUser currentUser, long organizationId, MoveOrganizationRequest request);
    OrganizationMembershipPageResponse getMemberships(CurrentUser currentUser, long organizationId, int page, int pageSize, String status);
}
