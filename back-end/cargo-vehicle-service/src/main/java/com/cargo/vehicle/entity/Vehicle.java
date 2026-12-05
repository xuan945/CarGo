package com.cargo.vehicle.entity;

import java.math.BigDecimal;

/**
 * 新车车源实体，对应数据库表 vehicle
 *
 * - id：新车车源主键。
 * - tenantId：车源所属租户，用于所有查询的租户隔离。
 * - organizationId：车源挂载门店或组织节点，用于 ABAC 行级范围判断。
 * - version：乐观锁版本，状态或内容更新成功后递增。
 * - brand：车辆品牌。
 * - series：车辆车系。
 * - model：具体车型名称。
 * - status：DRAFT 草稿或 PUBLISHED 已发布。
 * - listedPrice：挂牌价，可由 ABAC 列级规则决定是否遮蔽。
 */
public class Vehicle {
    private Long id;
    private Long tenantId;
    private Long organizationId;
    private Long version;
    private String brand;
    private String series;
    private String model;
    private String status;
    private BigDecimal listedPrice;

    public Vehicle() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getSeries() {
        return series;
    }

    public void setSeries(String series) {
        this.series = series;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public BigDecimal getListedPrice() {
        return listedPrice;
    }

    public void setListedPrice(BigDecimal listedPrice) {
        this.listedPrice = listedPrice;
    }
}
