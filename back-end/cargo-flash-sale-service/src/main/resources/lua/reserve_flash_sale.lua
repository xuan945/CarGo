local campaignKey = KEYS[1]
local buyersKey = KEYS[2]
local idempotencyKey = KEYS[3]
local now = tonumber(ARGV[1])
local customerId = ARGV[2]
local orderNo = ARGV[3]
local ttl = tonumber(ARGV[4])

local previous = redis.call('GET', idempotencyKey)
if previous then return {'DUPLICATE_REQUEST', previous} end
local status = redis.call('HGET', campaignKey, 'status')
if not status then return {'CAMPAIGN_NOT_CACHED', ''} end
if status ~= 'ACTIVE' then return {'CAMPAIGN_NOT_ACTIVE', ''} end
local startAt = tonumber(redis.call('HGET', campaignKey, 'startAt'))
local endAt = tonumber(redis.call('HGET', campaignKey, 'endAt'))
if now < startAt or now > endAt then return {'OUTSIDE_SALE_WINDOW', ''} end
if redis.call('SISMEMBER', buyersKey, customerId) == 1 then return {'ONE_ORDER_PER_CUSTOMER', ''} end
local stock = tonumber(redis.call('HGET', campaignKey, 'stock'))
if not stock or stock <= 0 then return {'SOLD_OUT', ''} end
redis.call('HINCRBY', campaignKey, 'stock', -1)
redis.call('SADD', buyersKey, customerId)
redis.call('SET', idempotencyKey, orderNo, 'EX', ttl)
redis.call('EXPIRE', buyersKey, ttl)
return {'ACCEPTED', orderNo}
