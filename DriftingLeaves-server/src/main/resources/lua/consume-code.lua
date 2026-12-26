-- 只删除与本次提交匹配的邮件码，保留补发的新码。
if redis.call('GET', KEYS[1]) == ARGV[1] then
    return redis.call('DEL', KEYS[1])
end
return 0
