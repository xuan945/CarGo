package com.cargo.auction.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Instant;

/**
 * POST /api/v1/auctions/{id}/schedule 审核排期请求 DTO，不对应数据库表
 *
 * - startAt：审核后的最终开始时间。
 * - endAt：审核后的最终结束时间。
 * - version：当前乐观锁版本。
 */
public record ScheduleAuctionRequest(
        @NotNull @Future Instant startAt,
        @NotNull @Future Instant endAt,
        @NotNull @PositiveOrZero Long version
) { }
