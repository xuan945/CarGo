package com.cargo.auction.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * 拍卖状态操作的通用乐观锁请求 DTO，不对应数据库表
 *
 * - version：客户端最后读取的拍卖版本。
 */
public record VersionRequest(@NotNull @PositiveOrZero Long version) { }
