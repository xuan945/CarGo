package com.cargo.auction.repository;

import com.cargo.auction.entity.Auction;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** auction 聚合的数据访问边界，包含拍卖、成功出价、结算、审计和 Outbox。 */
@Mapper
public interface AuctionRepository {
    String COLUMNS = """
            id, tenant_id AS tenantId, organization_id AS organizationId,
            pre_owned_vehicle_id AS preOwnedVehicleId, auction_no AS auctionNo,
            auction_type AS auctionType, starting_price AS startingPrice,
            reserve_price AS reservePrice, min_increment AS minIncrement,
            start_at AS startAt, end_at AS endAt,
            extension_threshold_sec AS extensionThresholdSec,
            extension_sec AS extensionSec, current_price AS currentPrice,
            current_bidder_id AS currentBidderId, status,
            bid_version AS bidVersion, version, created_by AS createdBy,
            submitted_by AS submittedBy, scheduled_by AS scheduledBy
            """;

    @Insert("""
            INSERT INTO auction (
                tenant_id, organization_id, pre_owned_vehicle_id, auction_no,
                auction_type, starting_price, reserve_price, min_increment,
                start_at, end_at, extension_threshold_sec, extension_sec,
                current_price, status, created_by
            ) VALUES (
                #{tenantId}, #{organizationId}, #{preOwnedVehicleId}, #{auctionNo},
                'ENGLISH', #{startingPrice}, #{reservePrice}, #{minIncrement},
                #{startAt}, #{endAt}, #{extensionThresholdSec}, #{extensionSec},
                #{startingPrice}, 'DRAFT', #{createdBy}
            )
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int create(Auction auction);

    @Select("SELECT " + COLUMNS + " FROM auction WHERE id = #{id}")
    Optional<Auction> findPublic(@Param("id") long id);

    @Select("SELECT " + COLUMNS + " FROM auction WHERE id = #{id} AND tenant_id = #{tenantId}")
    Optional<Auction> findManaged(@Param("id") long id, @Param("tenantId") long tenantId);

    @Select("""
            <script>
            SELECT 
            """ + COLUMNS + """
            FROM auction
            WHERE tenant_id = #{tenantId}
              AND organization_id IN
              <foreach collection="organizationIds" item="organizationId" open="(" separator="," close=")">
                #{organizationId}
              </foreach>
              AND (#{status} IS NULL OR status = #{status} OR (#{status} = 'ENDED' AND status IN ('SETTLING','SUCCESS','FAILED','CANCELLED')))
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Auction> list(
            @Param("tenantId") long tenantId,
            @Param("organizationIds") List<Long> organizationIds,
            @Param("status") String status,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Select("""
            <script>
            SELECT COUNT(1)
            FROM auction
            WHERE tenant_id = #{tenantId}
              AND organization_id IN
              <foreach collection="organizationIds" item="organizationId" open="(" separator="," close=")">
                #{organizationId}
              </foreach>
              AND (#{status} IS NULL OR status = #{status} OR (#{status} = 'ENDED' AND status IN ('SETTLING','SUCCESS','FAILED','CANCELLED')))
            </script>
            """)
    long count(
            @Param("tenantId") long tenantId,
            @Param("organizationIds") List<Long> organizationIds,
            @Param("status") String status
    );

    @Select("""
            SELECT 
            """ + COLUMNS + """
            FROM auction
            WHERE status IN ('SCHEDULED','RUNNING','SETTLING','SUCCESS','FAILED','CANCELLED')
              AND (#{status} IS NULL OR status = #{status} OR (#{status} IN ('ENDED','SETTLED') AND status IN ('SETTLING','SUCCESS','FAILED','CANCELLED')))
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<Auction> listPublic(
            @Param("status") String status,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Select("""
            SELECT COUNT(1)
            FROM auction
            WHERE status IN ('SCHEDULED','RUNNING','SETTLING','SUCCESS','FAILED','CANCELLED')
              AND (#{status} IS NULL OR status = #{status} OR (#{status} IN ('ENDED','SETTLED') AND status IN ('SETTLING','SUCCESS','FAILED','CANCELLED')))
            """)
    long countPublic(@Param("status") String status);

    @Update("""
            UPDATE auction
            SET starting_price = #{startingPrice}, reserve_price = #{reservePrice},
                min_increment = #{minIncrement}, start_at = #{startAt}, end_at = #{endAt},
                extension_threshold_sec = #{extensionThresholdSec}, extension_sec = #{extensionSec},
                current_price = #{startingPrice}, version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId}
              AND status = 'DRAFT' AND version = #{version}
            """)
    int updateDraft(Auction auction);

    @Update("""
            UPDATE auction
            SET status = 'PENDING_REVIEW', submitted_by = #{actorUserId}, version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId}
              AND status = 'DRAFT' AND version = #{version}
            """)
    int submit(
            @Param("id") long id,
            @Param("tenantId") long tenantId,
            @Param("actorUserId") long actorUserId,
            @Param("version") long version
    );

    @Update("""
            UPDATE auction
            SET status = 'SCHEDULED', submitted_by = #{actorUserId}, version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId}
              AND status = 'DRAFT' AND version = #{version}
            """)
    int publish(
            @Param("id") long id,
            @Param("tenantId") long tenantId,
            @Param("actorUserId") long actorUserId,
            @Param("version") long version
    );

    @Update("""
            UPDATE auction
            SET status = 'DRAFT', version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId}
              AND status IN ('SCHEDULED', 'RUNNING') AND version = #{version}
            """)
    int unpublish(@Param("id") long id, @Param("tenantId") long tenantId, @Param("version") long version);

    @Delete("DELETE FROM auction WHERE id = #{id} AND tenant_id = #{tenantId} AND status = 'DRAFT'")
    int deleteDraft(@Param("id") long id, @Param("tenantId") long tenantId);

    @Update("""
            UPDATE auction
            SET status = 'SCHEDULED', start_at = #{startAt}, end_at = #{endAt},
                scheduled_by = #{actorUserId}, version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId}
              AND status = 'PENDING_REVIEW' AND version = #{version}
            """)
    int schedule(
            @Param("id") long id,
            @Param("tenantId") long tenantId,
            @Param("actorUserId") long actorUserId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("version") long version
    );

    @Update("""
            UPDATE auction
            SET current_price = #{amount}, current_bidder_id = #{bidderUserId},
                bid_version = #{bidVersion}, end_at = #{endAt},
                status = 'RUNNING'
            WHERE id = #{id} AND bid_version < #{bidVersion}
              AND status IN ('SCHEDULED','RUNNING')
            """)
    int updateBidSnapshot(
            @Param("id") long id,
            @Param("amount") BigDecimal amount,
            @Param("bidderUserId") long bidderUserId,
            @Param("bidVersion") long bidVersion,
            @Param("endAt") Instant endAt
    );

    @Select("SELECT " + COLUMNS + " FROM auction WHERE status = 'SCHEDULED' AND start_at <= #{now} ORDER BY start_at ASC LIMIT #{limit}")
    List<Auction> findScheduledToStart(@Param("now") Instant now, @Param("limit") int limit);

    @Update("""
            UPDATE auction
            SET status = 'RUNNING', version = version + 1
            WHERE id = #{id} AND status = 'SCHEDULED' AND version = #{version}
            """)
    int markRunning(@Param("id") long id, @Param("version") long version);

    @Select("SELECT " + COLUMNS + " FROM auction WHERE status IN ('SCHEDULED', 'RUNNING') AND end_at <= #{now} ORDER BY end_at ASC LIMIT #{limit}")
    List<Auction> findDueForSettlement(@Param("now") Instant now, @Param("limit") int limit);

    @Insert("""
            INSERT IGNORE INTO auction_bid (
                auction_id, bid_no, user_id, amount, bid_version,
                idempotency_key, accepted_at
            ) VALUES (
                #{auctionId}, #{bidNo}, #{userId}, #{amount}, #{bidVersion},
                #{idempotencyKey}, #{acceptedAt}
            )
            """)
    int insertBid(
            @Param("auctionId") long auctionId,
            @Param("bidNo") String bidNo,
            @Param("userId") long userId,
            @Param("amount") BigDecimal amount,
            @Param("bidVersion") long bidVersion,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("acceptedAt") Instant acceptedAt
    );

    @Select("""
            SELECT bid_no AS bidNo, auction_id AS auctionId, amount, bid_version AS bidVersion,
                   accepted_at AS acceptedAt
            FROM auction_bid
            WHERE auction_id = #{auctionId}
            ORDER BY bid_version DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<com.cargo.auction.dto.AuctionBidRecordResponse> listBids(
            @Param("auctionId") long auctionId,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Select("SELECT COUNT(1) FROM auction_bid WHERE auction_id = #{auctionId}")
    long countBids(@Param("auctionId") long auctionId);

    @Update("""
            UPDATE auction
            SET status = #{targetStatus}, version = version + 1
            WHERE id = #{id} AND status IN ('SCHEDULED','RUNNING') AND version = #{version}
            """)
    int beginSettlement(
            @Param("id") long id,
            @Param("targetStatus") String targetStatus,
            @Param("version") long version
    );

    @Insert("""
            INSERT IGNORE INTO auction_settlement (
                auction_id, winner_user_id, winning_amount, result, settled_at
            ) VALUES (
                #{auctionId}, #{winnerUserId}, #{winningAmount}, #{result}, #{settledAt}
            )
            """)
    int createSettlement(
            @Param("auctionId") long auctionId,
            @Param("winnerUserId") Long winnerUserId,
            @Param("winningAmount") BigDecimal winningAmount,
            @Param("result") String result,
            @Param("settledAt") Instant settledAt
    );

    @Update("""
            UPDATE auction
            SET status = #{status}, version = version + 1
            WHERE id = #{id} AND tenant_id = #{tenantId}
              AND status = 'SETTLING' AND version = #{version}
            """)
    int confirmResult(
            @Param("id") long id,
            @Param("tenantId") long tenantId,
            @Param("status") String status,
            @Param("version") long version
    );

    @Update("""
            UPDATE auction_settlement
            SET result = #{result}, confirmed_at = #{confirmedAt}
            WHERE auction_id = #{auctionId} AND confirmed_at IS NULL
            """)
    int confirmSettlement(
            @Param("auctionId") long auctionId,
            @Param("result") String result,
            @Param("confirmedAt") Instant confirmedAt
    );

    @Insert("""
            INSERT INTO auction_audit_log (
                tenant_id, organization_id, actor_user_id, auction_id,
                action, request_id, before_json, after_json
            ) VALUES (
                #{tenantId}, #{organizationId}, #{actorUserId}, #{auctionId},
                #{action}, #{requestId}, CAST(#{beforeJson} AS JSON), CAST(#{afterJson} AS JSON)
            )
            """)
    int audit(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("actorUserId") Long actorUserId,
            @Param("auctionId") long auctionId,
            @Param("action") String action,
            @Param("requestId") String requestId,
            @Param("beforeJson") String beforeJson,
            @Param("afterJson") String afterJson
    );

    @Insert("""
            INSERT IGNORE INTO auction_outbox_event (
                event_id, aggregate_id, event_type, payload_json
            ) VALUES (
                #{eventId}, #{aggregateId}, #{eventType}, CAST(#{payloadJson} AS JSON)
            )
            """)
    int outbox(
            @Param("eventId") String eventId,
            @Param("aggregateId") long aggregateId,
            @Param("eventType") String eventType,
            @Param("payloadJson") String payloadJson
    );

    @Select("""
            SELECT id, event_id AS eventId, aggregate_id AS aggregateId,
                   event_type AS eventType, payload_json AS payloadJson, retry_count AS retryCount
            FROM auction_outbox_event
            WHERE status = 'NEW'
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<OutboxEvent> findPendingOutbox(@Param("limit") int limit);

    @Update("UPDATE auction_outbox_event SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP(3) WHERE id = #{id} AND status = 'NEW'")
    int markOutboxPublished(@Param("id") long id);

    @Update("UPDATE auction_outbox_event SET retry_count = retry_count + 1 WHERE id = #{id} AND status = 'NEW'")
    int incrementOutboxRetry(@Param("id") long id);

    record OutboxEvent(
            long id,
            String eventId,
            long aggregateId,
            String eventType,
            String payloadJson,
            int retryCount
    ) { }
}
