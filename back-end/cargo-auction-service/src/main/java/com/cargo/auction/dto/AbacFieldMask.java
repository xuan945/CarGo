package com.cargo.auction.dto;

/** 权限中心返回的单字段脱敏策略。 */
public record AbacFieldMask(String fieldName, String maskStrategy) { }
