package com.cargo.lead.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** 分配线索负责人请求 DTO。 */
public record AssignLeadRequest(
        @NotNull @Positive Long assigneeUserId,
        @NotNull @PositiveOrZero Long version
) { }
