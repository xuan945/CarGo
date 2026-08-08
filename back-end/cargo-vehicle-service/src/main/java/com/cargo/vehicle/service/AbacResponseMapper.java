package com.cargo.vehicle.service;

import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.entity.PreOwnedVehicle;
import com.cargo.vehicle.entity.Vehicle;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** 将权限中心的列级遮蔽指令应用到管理端车辆响应，避免直接序列化领域实体。 */
public final class AbacResponseMapper {
    private AbacResponseMapper() { }

    public static Map<String, Object> vehicle(Vehicle item, AbacDataScope scope) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", item.getId()); values.put("tenantId", item.getTenantId());
        values.put("organizationId", item.getOrganizationId()); values.put("brand", item.getBrand());
        values.put("series", item.getSeries()); values.put("model", item.getModel());
        values.put("listedPrice", item.getListedPrice()); values.put("status", item.getStatus());
        values.put("version", item.getVersion());
        return mask(values, scope);
    }

    public static Map<String, Object> preOwned(PreOwnedVehicle item, AbacDataScope scope) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", item.getId()); values.put("tenantId", item.getTenantId());
        values.put("organizationId", item.getOrganizationId()); values.put("brand", item.getBrand());
        values.put("series", item.getSeries()); values.put("model", item.getModel());
        values.put("vin", item.getVin()); values.put("listedPrice", item.getListedPrice());
        values.put("conditionSummary", item.getConditionSummary()); values.put("inspectionReportJson", item.getInspectionReportJson());
        values.put("status", item.getStatus()); values.put("version", item.getVersion());
        return mask(values, scope);
    }

    /** 将仅管理详情可见的收车成本加入响应，并继续交给 ABAC 列规则处理。 */
    public static Map<String, Object> addMasked(Map<String, Object> values, String fieldName, Object value, AbacDataScope scope) {
        Map<String, Object> copy = new LinkedHashMap<>(values);
        copy.put(fieldName, value);
        return mask(copy, scope);
    }

    private static Map<String, Object> mask(Map<String, Object> values, AbacDataScope scope) {
        Map<String, Object> result = new LinkedHashMap<>(values);
        for (AbacDataScope.FieldMask field : scope.fieldMasks()) {
            String key = camel(field.fieldName());
            if (!result.containsKey(key)) continue;
            if ("FULL_MASK".equalsIgnoreCase(field.maskStrategy())) result.put(key, "******");
            else if ("PARTIAL_MASK".equalsIgnoreCase(field.maskStrategy())) result.put(key, partial(result.get(key)));
        }
        return result;
    }

    private static String camel(String value) {
        StringBuilder out = new StringBuilder(); boolean upper = false;
        String text = value == null ? "" : value.toLowerCase(Locale.ROOT);
        for (char c : text.toCharArray()) {
            if (c == '_') { upper = true; continue; }
            out.append(upper ? Character.toUpperCase(c) : c); upper = false;
        }
        return out.toString();
    }

    private static String partial(Object value) {
        if (value == null) return "******";
        String text = String.valueOf(value); if (text.length() < 3) return "******";
        int keep = Math.max(1, (int) Math.floor(text.length() * 0.15));
        return text.substring(0, keep) + "******" + text.substring(text.length() - keep);
    }
}
