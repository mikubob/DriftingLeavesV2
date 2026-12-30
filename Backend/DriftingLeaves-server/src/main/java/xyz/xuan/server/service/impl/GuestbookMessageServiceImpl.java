package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.server.mapper.GuestbookMessageMapper;
import xyz.xuan.server.service.GuestbookMessageService;
import org.springframework.stereotype.Service;

/**
 * 留言服务实现
 */
@Service("guestbookMessageService")
public class GuestbookMessageServiceImpl extends ServiceImpl<GuestbookMessageMapper, GuestbookMessage> implements GuestbookMessageService {
}
