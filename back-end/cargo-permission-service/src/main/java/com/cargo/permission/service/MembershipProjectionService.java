package com.cargo.permission.service;

import com.cargo.permission.dto.MembershipProjectionEvent;

/**
 * 组织成员关系投影业务接口。
 *
 * 将组织服务发送的成员业务事实同步为权限中心的关系元组。
 */
public interface MembershipProjectionService {
    void consume(MembershipProjectionEvent event);
}
