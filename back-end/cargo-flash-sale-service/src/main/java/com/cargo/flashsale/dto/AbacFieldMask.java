package com.cargo.flashsale.dto;

/** 权限中心返回的秒杀字段脱敏指令。 */
public record AbacFieldMask(String fieldName, String maskStrategy) { }
