package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.GuestbookMessage;
import com.xuan.mapper.GuestbookMessageMapper;
import com.xuan.service.GuestbookMessageService;
import org.springframework.stereotype.Service;

/**
 * 留言服务实现
 */
@Service("guestbookMessageService")
public class GuestbookMessageServiceImpl extends ServiceImpl<GuestbookMessageMapper, GuestbookMessage> implements GuestbookMessageService {
}
