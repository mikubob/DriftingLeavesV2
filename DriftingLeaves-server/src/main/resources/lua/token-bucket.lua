-- 使用 Redis 时钟，避免应用实例之间的时钟偏差。
redis.replicate_commands()
local key = KEYS[1]
local capacity = tonumber(ARGV[1])
local rate = tonumber(ARGV[2]) / tonumber(ARGV[3])
local clock = redis.call('TIME')
local now = clock[1] * 1000 + math.floor(clock[2] / 1000)
local state = redis.call('HMGET', key, 'tokens', 'updated')
local tokens = tonumber(state[1]) or capacity
local updated = tonumber(state[2]) or now
now = math.max(now, updated)
tokens = math.min(capacity, tokens + (now - updated) * rate)

-- 拒绝请求时不改写状态，返回距离下一个令牌的毫秒数。
if tokens < 1 then
    return math.ceil((1 - tokens) / rate)
end
tokens = tokens - 1
redis.call('HSET', key, 'tokens', tokens, 'updated', now)
-- 等到桶自然回满后再回收，空闲桶无需常驻 Redis。
redis.call('PEXPIRE', key, math.ceil((capacity - tokens) / rate))
return 0
