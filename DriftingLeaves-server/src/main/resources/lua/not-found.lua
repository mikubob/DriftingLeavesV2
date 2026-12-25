-- 60 秒内第 21 次命中未知路由时封禁一天，不延长已有封禁。
local count = redis.call('INCR', KEYS[1])
if count == 1 then
    redis.call('EXPIRE', KEYS[1], 60)
elseif count > 20 then
    redis.call('SET', KEYS[2], '1', 'EX', 86400, 'NX')
end
return count
