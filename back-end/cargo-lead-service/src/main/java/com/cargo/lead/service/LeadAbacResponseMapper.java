package com.cargo.lead.service;

import com.cargo.lead.dto.AbacFieldMask;
import com.cargo.lead.dto.LeadDetailResponse;
import java.util.List;

/**
 * 线索响应列级遮蔽映射器
 *
 * 只处理权限中心返回的字段遮蔽指令，不参与 RBAC 或 ABAC 行级范围判断。
 */
public final class LeadAbacResponseMapper {
    private LeadAbacResponseMapper() {
    }

    /** 将姓名和手机号遮蔽策略应用到不可变线索详情 DTO */
    public static LeadDetailResponse mask(LeadDetailResponse value, List<AbacFieldMask> masks) {
        String contactName = value.contactName();
        String mobile = value.mobile();
        for (AbacFieldMask mask : masks == null ? List.<AbacFieldMask>of() : masks) {
            String normalizedField = mask.fieldName() == null
                    ? ""
                    : mask.fieldName().toLowerCase().replace("_", "");
            if (normalizedField.equals("contactname")) {
                contactName = apply(contactName, mask.maskStrategy());
            }
            if (normalizedField.equals("mobile")) {
                mobile = apply(mobile, mask.maskStrategy());
            }
        }
        return new LeadDetailResponse(
                value.id(),
                value.vehicleId(),
                value.vehicleType(),
                value.organizationId(),
                value.leadType(),
                contactName,
                mobile,
                value.status(),
                value.assigneeUserId(),
                value.canAssign(),
                value.appointmentAt(),
                value.version()
        );
    }

    /** 根据 NONE、PARTIAL_MASK 或 FULL_MASK 生成安全字段值 */
    private static String apply(String value, String strategy) {
        if (value == null) {
            return null;
        }
        if ("FULL_MASK".equalsIgnoreCase(strategy)) {
            return "******";
        }
        if (!"PARTIAL_MASK".equalsIgnoreCase(strategy)) {
            return value;
        }
        if (value.length() < 3) {
            return "******";
        }

        int visibleLength = Math.max(1, (int) Math.floor(value.length() * 0.15));
        String prefix = value.substring(0, visibleLength);
        String suffix = value.substring(value.length() - visibleLength);
        return prefix + "******" + suffix;
    }
}
