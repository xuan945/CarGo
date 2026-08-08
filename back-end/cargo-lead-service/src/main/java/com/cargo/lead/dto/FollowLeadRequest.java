package com.cargo.lead.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** 销售跟进线索请求 DTO，使用版本号防止并发覆盖。 */
public record FollowLeadRequest(
        @NotBlank String status,
        @Size(max = 2000) String content,
        @NotNull @PositiveOrZero Long version
) { }
