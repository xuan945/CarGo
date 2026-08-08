package com.cargo.permission.dto;

/**
 * 内部授权校验接口的响应 DTO。
 *
 * 不对应数据库表，只返回决策结果和拒绝原因码。
 *
 * - allowed：是否允许执行动作。
 * - reason：决策原因，ALLOWED 或 POLICY_NOT_MATCHED。
 */
public record AuthorizationCheckResponse(boolean allowed, String reason) { }
