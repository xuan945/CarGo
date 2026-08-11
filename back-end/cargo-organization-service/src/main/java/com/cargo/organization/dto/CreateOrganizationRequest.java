package com.cargo.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 创建组织接口 POST /api/v1/organizations 的请求 DTO。
 *
 * 接收当前租户内新建组织节点的参数。本 DTO 不对应数据库表；租户 ID 从 access token 获取。
 *
 * - parentId：父组织 ID；创建根组织时为 null。
 * - orgType：组织类型。
 *   枚举值：CLUSTER（集团）、REGION（区域）、SUBSIDIARY（子公司）、STORE（门店）、GROUP（组）。
 * - name：组织名称，不能为空，最长 128 个字符。
 * - storeBusinessType：门店业务类型；仅 orgType 为 STORE 时必填。
 */
public record CreateOrganizationRequest(
        Long parentId,
        @NotNull(message = "组织类型不能为空") String orgType,
        @NotBlank(message = "组织名称不能为空") @Size(max = 128, message = "组织名称不能超过128个字符") String name,
        String storeBusinessType
) { }
