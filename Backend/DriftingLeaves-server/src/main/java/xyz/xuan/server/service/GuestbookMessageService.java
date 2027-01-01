package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.GuestbookMessageReplyDTO;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.GuestbookMessageQueryDTO;
import xyz.xuan.pojo.dto.blog.GuestbookMessageDTO;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.pojo.vo.GuestbookMessageResultVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageDetailVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageListVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageVO;

import java.util.List;

/**
 * 留言与回复服务
 */
public interface GuestbookMessageService extends IService<GuestbookMessage> {

    /**
     * 查询已通过且可见的主留言和回复
     *
     * @param pageQuery 分页条件
     * @return 主留言分页结果
     */
    PageResult<GuestbookMessageVO> getGuestbookMessagePage(PageQuery pageQuery);

    /**
     * 发表主留言
     *
     * @param guestbookMessageDTO 留言正文和私密设置
     * @return 新主留言 ID 和审核状态
     */
    GuestbookMessageResultVO addGuestbookMessage(GuestbookMessageDTO guestbookMessageDTO);

    /**
     * 按管理范围查询留言和回复
     *
     * @param guestbookMessageQueryDTO 分页和筛选条件
     * @return 留言和回复分页结果
     */
    PageResult<GuestbookMessageListVO> getAdminMessagePage(GuestbookMessageQueryDTO guestbookMessageQueryDTO);

    /**
     * 查询指定留言的讨论上下文
     *
     * @param id 留言 ID
     * @return 留言和上下文
     */
    GuestbookMessageDetailVO getGuestbookMessageDetail(Long id);

    /**
     * 通过后台回复留言
     *
     * @param id                       直接回复目标 ID
     * @param guestbookMessageReplyDTO 回复内容
     * @return 新回复 ID
     */
    Long replyGuestbookMessage(Long id, GuestbookMessageReplyDTO guestbookMessageReplyDTO);

    /**
     * 批量通过待审主留言
     *
     * @param ids 留言 ID 列表
     */
    void approveGuestbookMessages(List<Long> ids);

    /**
     * 永久删除选中的留言及其全部下级回复
     *
     * @param ids 留言 ID 列表
     */
    void deleteGuestbookMessages(List<Long> ids);
}
