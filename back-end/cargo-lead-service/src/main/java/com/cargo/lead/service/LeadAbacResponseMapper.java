package com.cargo.lead.service;

import com.cargo.lead.dto.AbacFieldMask;
import com.cargo.lead.dto.LeadDetailResponse;
import java.util.List;

public final class LeadAbacResponseMapper {
    private LeadAbacResponseMapper() { }

    public static LeadDetailResponse mask(LeadDetailResponse value, List<AbacFieldMask> masks) {
        String contactName = value.contactName();
        String mobile = value.mobile();
        for (AbacFieldMask mask : masks == null ? List.<AbacFieldMask>of() : masks) {
            String field = mask.fieldName() == null ? "" : mask.fieldName().toLowerCase().replace("_", "");
            if (field.equals("contactname")) {
                contactName = apply(contactName, mask.maskStrategy());
            }
            if (field.equals("mobile")) {
                mobile = apply(mobile, mask.maskStrategy());
            }
        }
        return new LeadDetailResponse(value.id(), value.vehicleId(), value.vehicleType(), value.organizationId(), value.leadType(), contactName, mobile, value.status(), value.assigneeUserId(), value.canAssign(), value.appointmentAt(), value.version());
    }

    private static String apply(String value, String strategy) {
        if (value == null) return null;
        if ("FULL_MASK".equalsIgnoreCase(strategy)) return "******";
        if (!"PARTIAL_MASK".equalsIgnoreCase(strategy)) return value;
        if (value.length() < 3) return "******";
        int keep = Math.max(1, (int) Math.floor(value.length() * .15));
        return value.substring(0, keep) + "******" + value.substring(value.length() - keep);
    }
}
