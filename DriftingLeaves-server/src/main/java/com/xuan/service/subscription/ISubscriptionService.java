package com.xuan.service.subscription;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.SubscriptionQueryDTO;
import com.xuan.vo.subscription.SubscriptionRowVO;

import java.util.List;

/**
 * 订阅管理以及文章发布、留言回复的异步通知。
 */
public interface ISubscriptionService {

    /**
     * 分页查询全站邮件订阅，按 ID 查询时也返回分页结果。
     *
     * @param subscriptionQueryDTO 查询条件
     * @return 当前页和匹配总数
     */
    IPage<SubscriptionRowVO> pageSubscriptions(SubscriptionQueryDTO subscriptionQueryDTO);

    /**
     * 整批激活或退订，不代用户确认邮箱。
     *
     * @param subscriptionIds 订阅 ID 列表
     * @param status 1 激活，2 退订
     */
    void batchUpdateSubscriptionStatus(List<Long> subscriptionIds, Integer status);

    /**
     * 整批删除订阅，不影响账号。
     *
     * @param subscriptionIds 订阅 ID 列表
     */
    void batchDeleteSubscriptions(List<Long> subscriptionIds);

    /**
     * 首发时公开的文章在投递前还要满足公开条件。
     *
     * @param articleId 本次首次发布的文章 ID
     */
    void notifyArticlePublished(Long articleId);

    /**
     * 回复提交后，只通知有权查看整条分支且愿意接收邮件的直接父留言作者。
     *
     * @param replyIds 本次实际通过的回复 ID
     */
    void notifyMessageReplies(List<Long> replyIds);
}
