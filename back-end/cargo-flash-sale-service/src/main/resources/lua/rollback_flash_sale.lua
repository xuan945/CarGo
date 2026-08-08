local campaignKey = KEYS[1]
local buyersKey = KEYS[2]
local idempotencyKey = KEYS[3]
local customerId = ARGV[1]
if redis.call('SREM', buyersKey, customerId) == 1 then
  redis.call('HINCRBY', campaignKey, 'stock', 1)
end
redis.call('DEL', idempotencyKey)
return 1
