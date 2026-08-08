package com.cargo.permission.service;

import com.cargo.permission.dto.OrganizationStatusProjectionEvent;

/**
 * 组织状态子树关系投影服务
 */
public interface OrganizationStatusProjectionService {
    void consume(OrganizationStatusProjectionEvent event);
}
