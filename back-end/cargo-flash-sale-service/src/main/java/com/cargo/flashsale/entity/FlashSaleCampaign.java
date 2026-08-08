package com.cargo.flashsale.entity;

import java.math.BigDecimal;
import java.time.Instant;

/** 新车秒杀活动实体，对应 flash_sale_campaign */
public class FlashSaleCampaign {
    private Long id; private long tenantId; private long organizationId; private long vehicleId; private String title;
    private BigDecimal fixedPrice; private int totalStock; private int soldStock; private Instant startAt; private Instant endAt; private String status; private long version; private long createdBy;
    public FlashSaleCampaign() { }
    public Long getId(){return id;} public void setId(Long id){this.id=id;} public long getTenantId(){return tenantId;} public void setTenantId(long value){tenantId=value;}
    public long getOrganizationId(){return organizationId;} public void setOrganizationId(long value){organizationId=value;} public long getVehicleId(){return vehicleId;} public void setVehicleId(long value){vehicleId=value;}
    public String getTitle(){return title;} public void setTitle(String value){title=value;} public BigDecimal getFixedPrice(){return fixedPrice;} public void setFixedPrice(BigDecimal value){fixedPrice=value;}
    public int getTotalStock(){return totalStock;} public void setTotalStock(int value){totalStock=value;} public int getSoldStock(){return soldStock;} public void setSoldStock(int value){soldStock=value;}
    public Instant getStartAt(){return startAt;} public void setStartAt(Instant value){startAt=value;} public Instant getEndAt(){return endAt;} public void setEndAt(Instant value){endAt=value;}
    public String getStatus(){return status;} public void setStatus(String value){status=value;} public long getVersion(){return version;} public void setVersion(long value){version=value;}
    public long getCreatedBy(){return createdBy;} public void setCreatedBy(long value){createdBy=value;}
}
