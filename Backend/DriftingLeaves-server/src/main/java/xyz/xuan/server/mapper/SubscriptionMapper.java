package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.admin.SubscriptionQueryDTO;
import xyz.xuan.pojo.entity.Subscription;
import xyz.xuan.pojo.enums.SubscriptionNotification;
import xyz.xuan.pojo.vo.admin.SubscriptionDetailVO;
import xyz.xuan.pojo.vo.admin.SubscriptionListVO;

import java.util.List;

/**
 * 邮件订阅映射
 */
public interface SubscriptionMapper extends BaseMapper<Subscription> {

    /**
     * 按用户名、当前邮箱和两项状态分页查询订阅
     *
     * @param page                 分页参数
     * @param subscriptionQueryDTO 订阅筛选条件
     * @return 订阅分页结果
     */
    Page<SubscriptionListVO> selectSubscriptionPage(Page<SubscriptionListVO> page,
                                                    @Param("query") SubscriptionQueryDTO subscriptionQueryDTO);

    /**
     * 查询订阅详情及当前账号资料
     *
     * @param userId 订阅用户 ID
     * @return 订阅详情，无记录时为空
     */
    SubscriptionDetailVO selectSubscriptionDetail(@Param("userId") Long userId);

    /**
     * 发信前按通知类型核对账号、邮箱和订阅资格
     *
     * @param userId       收件用户 ID
     * @param notification 通知类型
     * @return 当前已验证邮箱，不符合投递条件时为空
     */
    String selectNotificationEmail(@Param("userId") Long userId,
                                   @Param("notification") SubscriptionNotification notification);

    /**
     * 按用户 ID 升序读取文章首次公开时已订阅且当前可投递的用户
     *
     * @param articleId  文章 ID
     * @param lastUserId 上批最后一个用户 ID
     * @return 本批收件用户 ID
     */
    List<Long> selectArticleSubscriberIds(@Param("articleId") Long articleId, @Param("lastUserId") Long lastUserId);

    /**
     * 逐封复核文章公开状态和收件资格
     *
     * @param articleId 文章 ID
     * @param userId    收件用户 ID
     * @return 当前已验证邮箱，不符合条件时为空
     */
    String selectArticleNotificationEmail(@Param("articleId") Long articleId, @Param("userId") Long userId);
}
