package com.cargo.permission.event;

/**
 * 资源目录发布事件 DTO
 *
 * 发布后的消费者据此失效目录和权限表单缓存
 * 本 DTO 不对应数据库表
 *
 * - catalogVersion：刚发布的不可变目录版本
 */
public record CatalogChangedEvent(long catalogVersion) { }
