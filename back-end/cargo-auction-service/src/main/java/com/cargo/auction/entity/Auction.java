package com.cargo.auction.entity;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 拍卖实体，对应 auction 表
 *
 * - id：拍卖主键。
 * - tenantId、organizationId：卖方租户与二手车门店。
 * - preOwnedVehicleId：已发布二手车车源。
 * - auctionNo：全局唯一拍卖号。
 * - startingPrice、reservePrice、minIncrement：英式竞价价格规则。
 * - startAt、endAt：竞价时间窗口，endAt 可因出价延长。
 * - extensionThresholdSec、extensionSec：自动延时规则。
 * - currentPrice、currentBidderId、bidVersion：Redis 权威竞价状态的数据库快照。
 * - status：DRAFT、PENDING_REVIEW、SCHEDULED、RUNNING、SETTLING、SUCCESS、FAILED或CANCELLED。
 * - version：管理操作乐观锁。
 * - createdBy、submittedBy、scheduledBy：创建、提交和排期操作人。
 */
public class Auction {
    private Long id;
    private Long tenantId;
    private Long organizationId;
    private Long preOwnedVehicleId;
    private String auctionNo;
    private String auctionType;
    private BigDecimal startingPrice;
    private BigDecimal reservePrice;
    private BigDecimal minIncrement;
    private Instant startAt;
    private Instant endAt;
    private Integer extensionThresholdSec;
    private Integer extensionSec;
    private BigDecimal currentPrice;
    private Long currentBidderId;
    private String status;
    private Long bidVersion;
    private Long version;
    private Long createdBy;
    private Long submittedBy;
    private Long scheduledBy;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getOrganizationId() { return organizationId; }
    public void setOrganizationId(Long organizationId) { this.organizationId = organizationId; }
    public Long getPreOwnedVehicleId() { return preOwnedVehicleId; }
    public void setPreOwnedVehicleId(Long value) { this.preOwnedVehicleId = value; }
    public String getAuctionNo() { return auctionNo; }
    public void setAuctionNo(String auctionNo) { this.auctionNo = auctionNo; }
    public String getAuctionType() { return auctionType; }
    public void setAuctionType(String auctionType) { this.auctionType = auctionType; }
    public BigDecimal getStartingPrice() { return startingPrice; }
    public void setStartingPrice(BigDecimal value) { this.startingPrice = value; }
    public BigDecimal getReservePrice() { return reservePrice; }
    public void setReservePrice(BigDecimal value) { this.reservePrice = value; }
    public BigDecimal getMinIncrement() { return minIncrement; }
    public void setMinIncrement(BigDecimal value) { this.minIncrement = value; }
    public Instant getStartAt() { return startAt; }
    public void setStartAt(Instant startAt) { this.startAt = startAt; }
    public Instant getEndAt() { return endAt; }
    public void setEndAt(Instant endAt) { this.endAt = endAt; }
    public Integer getExtensionThresholdSec() { return extensionThresholdSec; }
    public void setExtensionThresholdSec(Integer value) { this.extensionThresholdSec = value; }
    public Integer getExtensionSec() { return extensionSec; }
    public void setExtensionSec(Integer extensionSec) { this.extensionSec = extensionSec; }
    public BigDecimal getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(BigDecimal currentPrice) { this.currentPrice = currentPrice; }
    public Long getCurrentBidderId() { return currentBidderId; }
    public void setCurrentBidderId(Long currentBidderId) { this.currentBidderId = currentBidderId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getBidVersion() { return bidVersion; }
    public void setBidVersion(Long bidVersion) { this.bidVersion = bidVersion; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public Long getSubmittedBy() { return submittedBy; }
    public void setSubmittedBy(Long submittedBy) { this.submittedBy = submittedBy; }
    public Long getScheduledBy() { return scheduledBy; }
    public void setScheduledBy(Long scheduledBy) { this.scheduledBy = scheduledBy; }
}
