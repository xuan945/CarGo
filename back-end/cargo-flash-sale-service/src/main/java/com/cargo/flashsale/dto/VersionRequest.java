package com.cargo.flashsale.dto;

/**
 * 秒杀活动状态切换的版本请求 DTO
 *
 * 不对应数据库表
 *
 * - version：活动当前乐观锁版本
 */
public record VersionRequest(long version) { }
