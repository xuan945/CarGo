package com.cargo.flashsale.entity;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 新车秒杀活动实体，对应数据库表 flash_sale_campaign
 *
 * - id：活动主键。
 * - tenantId：活动所属租户。
 * - organizationId：活动挂载的组织节点，用于 ABAC 行级范围判断。
 * - vehicleId：参与秒杀的新车车源主键。
 * - title：活动展示标题。
 * - fixedPrice：秒杀固定成交价。
 * - totalStock：活动总库存，发布后不允许随意扩大。
 * - soldStock：已售库存，由 Redis Lua 与异步订单落库共同维护。
 * - startAt、endAt：活动有效时间窗口。
 * - status：DRAFT、PUBLISHED 或 OFF_SHELF。
 * - version：数据库乐观锁版本。
 * - createdBy：创建活动的后台用户 ID。
 */
public class FlashSaleCampaign {
    private Long id;
    private long tenantId;
    private long organizationId;
    private long vehicleId;
    private String title;
    private BigDecimal fixedPrice;
    private int totalStock;
    private int soldStock;
    private Instant startAt;
    private Instant endAt;
    private String status;
    private long version;
    private long createdBy;

    public FlashSaleCampaign() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getTenantId() {
        return tenantId;
    }

    public void setTenantId(long tenantId) {
        this.tenantId = tenantId;
    }

    public long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(long organizationId) {
        this.organizationId = organizationId;
    }

    public long getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(long vehicleId) {
        this.vehicleId = vehicleId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public BigDecimal getFixedPrice() {
        return fixedPrice;
    }

    public void setFixedPrice(BigDecimal fixedPrice) {
        this.fixedPrice = fixedPrice;
    }

    public int getTotalStock() {
        return totalStock;
    }

    public void setTotalStock(int totalStock) {
        this.totalStock = totalStock;
    }

    public int getSoldStock() {
        return soldStock;
    }

    public void setSoldStock(int soldStock) {
        this.soldStock = soldStock;
    }

    public Instant getStartAt() {
        return startAt;
    }

    public void setStartAt(Instant startAt) {
        this.startAt = startAt;
    }

    public Instant getEndAt() {
        return endAt;
    }

    public void setEndAt(Instant endAt) {
        this.endAt = endAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }

    public long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(long createdBy) {
        this.createdBy = createdBy;
    }
}
