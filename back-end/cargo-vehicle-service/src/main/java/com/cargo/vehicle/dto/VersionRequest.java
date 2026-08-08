package com.cargo.vehicle.dto;

import jakarta.validation.constraints.PositiveOrZero;

/**
 * 车辆状态变更接口的乐观锁版本请求 DTO
 *
 * 用于发布操作，统一通过 JSON 请求体传递版本
 * 本 DTO 不对应数据库表
 *
 * - version：当前车辆记录的乐观锁版本，必须为非负数
 */
public record VersionRequest(@PositiveOrZero long version) { }
