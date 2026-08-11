package com.cargo.lead.entity;

import java.time.Instant;

/**
 * 销售线索实体，对应数据库表 sales_lead
 *
 * 姓名和手机号以明文保存，列级敏感信息由 ABAC 响应规则脱敏。
 *
 * - vehicleType：车源类型，NEW 表示新车，PRE_OWNED 表示二手车。
 * - status：线索生命周期，NEW、CONTACTED、APPOINTED、VISITED、WON 或 LOST。
 */
public class SalesLead {
    private Long id;
    private Long tenantId;
    private Long organizationId;
    private Long vehicleId;
    private Long assigneeUserId;
    private Long version;
    private String leadType;
    private String vehicleType;
    private String status;
    private String contactName;
    private String mobile;
    private Instant appointmentAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getOrganizationId() { return organizationId; }
    public void setOrganizationId(Long organizationId) { this.organizationId = organizationId; }
    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }
    public Long getAssigneeUserId() { return assigneeUserId; }
    public void setAssigneeUserId(Long assigneeUserId) { this.assigneeUserId = assigneeUserId; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getLeadType() { return leadType; }
    public void setLeadType(String leadType) { this.leadType = leadType; }
    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }
    public Instant getAppointmentAt() { return appointmentAt; }
    public void setAppointmentAt(Instant appointmentAt) { this.appointmentAt = appointmentAt; }
}
