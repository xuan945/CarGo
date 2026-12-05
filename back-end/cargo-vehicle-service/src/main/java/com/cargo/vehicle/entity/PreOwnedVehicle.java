package com.cargo.vehicle.entity;

import java.math.BigDecimal;

/**
 * 二手车车源实体，对应数据库表 pre_owned_vehicle
 *
 * - id：二手车车源主键。
 * - tenantId：车源所属租户。
 * - organizationId：车源挂载的二手车门店或组织节点。
 * - brand、series、model：车辆品牌、车系和车型。
 * - vin：车辆识别码明文，仅可在授权管理场景使用，禁止暴露给消费者端。
 * - vinHash：VIN 的稳定摘要，用于去重查询，不用于还原 VIN。
 * - listedPrice：二手车挂牌价，可由 ABAC 列级规则决定是否遮蔽。
 * - conditionSummary：车辆状况摘要。
 * - inspectionReportJson：结构化检测报告 JSON，仅允许通过响应 DTO 输出安全字段。
 * - status：DRAFT 草稿、PUBLISHED 已发布或 AUCTIONING 拍卖中。
 * - version：数据库乐观锁版本。
 */
public class PreOwnedVehicle {
    private Long id;
    private Long tenantId;
    private Long organizationId;
    private String brand;
    private String series;
    private String model;
    private String vin;
    private String vinHash;
    private BigDecimal listedPrice;
    private String conditionSummary;
    private String inspectionReportJson;
    private String status;
    private Long version;

    public PreOwnedVehicle() {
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

    public String getVin() {
        return vin;
    }

    public void setVin(String vin) {
        this.vin = vin;
    }

    public String getVinHash() {
        return vinHash;
    }

    public void setVinHash(String vinHash) {
        this.vinHash = vinHash;
    }

    public BigDecimal getListedPrice() {
        return listedPrice;
    }

    public void setListedPrice(BigDecimal listedPrice) {
        this.listedPrice = listedPrice;
    }

    public String getConditionSummary() {
        return conditionSummary;
    }

    public void setConditionSummary(String conditionSummary) {
        this.conditionSummary = conditionSummary;
    }

    public String getInspectionReportJson() {
        return inspectionReportJson;
    }

    public void setInspectionReportJson(String inspectionReportJson) {
        this.inspectionReportJson = inspectionReportJson;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
