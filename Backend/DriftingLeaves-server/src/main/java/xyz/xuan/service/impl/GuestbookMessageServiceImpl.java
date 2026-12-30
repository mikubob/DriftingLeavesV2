package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.GuestbookMessage;
import xyz.xuan.mapper.GuestbookMessageMapper;
import xyz.xuan.service.GuestbookMessageService;
import org.springframework.stereotype.Service;

/**
 * 留言服务实现
 */
@Service("guestbookMessageService")
public class GuestbookMessageServiceImpl extends ServiceImpl<GuestbookMessageMapper, GuestbookMessage> implements GuestbookMessageService {
}
