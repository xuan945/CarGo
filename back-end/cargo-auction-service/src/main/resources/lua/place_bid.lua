local cached = redis.call('GET', KEYS[2])
if cached then
    local replay = cjson.decode(cached)
    replay.replayed = true
    return cjson.encode(replay)
end

local now = tonumber(ARGV[1])
local bidder = ARGV[2]
local amount = tonumber(ARGV[3])
local bidNo = ARGV[4]
local rateLimit = tonumber(ARGV[5])
local idempotencyTtl = tonumber(ARGV[6])

if redis.call('EXISTS', KEYS[4]) == 1 then
    return cjson.encode({code = 'RISK_BLOCKED'})
end

local rate = redis.call('INCR', KEYS[3])
if rate == 1 then
    redis.call('EXPIRE', KEYS[3], 1)
end
if rate > rateLimit then
    return cjson.encode({code = 'BID_RATE_LIMITED'})
end

local status = redis.call('HGET', KEYS[1], 'status')
local startAt = tonumber(redis.call('HGET', KEYS[1], 'startAt'))
local endAt = tonumber(redis.call('HGET', KEYS[1], 'endAt'))
if status == 'SCHEDULED' and now >= startAt then
    status = 'RUNNING'
    redis.call('HSET', KEYS[1], 'status', status)
end
if status ~= 'RUNNING' then
    return cjson.encode({code = 'AUCTION_NOT_RUNNING'})
end
if now < startAt or now > endAt then
    return cjson.encode({code = 'OUTSIDE_BID_WINDOW'})
end

local currentPrice = tonumber(redis.call('HGET', KEYS[1], 'currentPrice'))
local minIncrement = tonumber(redis.call('HGET', KEYS[1], 'minIncrement'))
if amount < currentPrice + minIncrement then
    return cjson.encode({code = 'BID_TOO_LOW', minimumAmount = tostring(currentPrice + minIncrement)})
end

local version = tonumber(redis.call('HGET', KEYS[1], 'version')) + 1
local thresholdMs = tonumber(redis.call('HGET', KEYS[1], 'extensionThresholdSec')) * 1000
local extensionMs = tonumber(redis.call('HGET', KEYS[1], 'extensionSec')) * 1000
local extended = false
if endAt - now <= thresholdMs then
    endAt = endAt + extensionMs
    extended = true
end

redis.call('HSET', KEYS[1],
    'currentPrice', tostring(amount),
    'currentBidderId', bidder,
    'version', tostring(version),
    'endAt', tostring(endAt),
    'status', 'RUNNING')

local result = cjson.encode({
    code = 'SUCCESS',
    bidNo = bidNo,
    amount = tostring(amount),
    version = tostring(version),
    endAt = tostring(endAt),
    acceptedAt = tostring(now),
    extended = extended,
    replayed = false
})
redis.call('SET', KEYS[2], result, 'EX', idempotencyTtl)
return result
