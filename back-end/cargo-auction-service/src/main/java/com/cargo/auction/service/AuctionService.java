package com.cargo.auction.service;

import com.cargo.auction.dto.AuctionPageResponse;
import com.cargo.auction.dto.AuctionResponse;
import com.cargo.auction.dto.BidResponse;
import com.cargo.auction.dto.AuctionBidPageResponse;
import com.cargo.auction.dto.ConfirmAuctionResultRequest;
import com.cargo.auction.dto.CreateAuctionRequest;
import com.cargo.auction.dto.PlaceBidRequest;
import com.cargo.auction.dto.ScheduleAuctionRequest;
import com.cargo.auction.dto.UpdateAuctionRequest;
import com.cargo.auction.dto.VersionRequest;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;

/** 拍卖编排、竞价、结拍与结果确认业务接口。 */
public interface AuctionService {
    AuctionResponse create(CurrentUser user, CreateAuctionRequest request, String requestId);

    AuctionResponse update(CurrentUser user, long id, UpdateAuctionRequest request, String requestId);

    AuctionResponse publish(CurrentUser user, long id, VersionRequest request, String requestId);

    AuctionResponse unpublish(CurrentUser user, long id, VersionRequest request, String requestId);

    void delete(CurrentUser user, long id, String requestId);

    AuctionResponse schedule(CurrentUser user, long id, ScheduleAuctionRequest request, String requestId);

    AuctionResponse detail(CurrentUser user, long id);

    AuctionPageResponse list(
            CurrentUser user,
            Long organizationId,
            String status,
            int page,
            int pageSize
    );

    BidResponse bid(
            CurrentUser user,
            long id,
            String idempotencyKey,
            PlaceBidRequest request,
            String requestId
    );

    AuctionBidPageResponse listBids(CurrentUser user, long id, int page, int pageSize);

    AuctionResponse settle(long id, String requestId);

    AuctionResponse confirm(
            CurrentUser user,
            long id,
            ConfirmAuctionResultRequest request,
            String requestId
    );
}
