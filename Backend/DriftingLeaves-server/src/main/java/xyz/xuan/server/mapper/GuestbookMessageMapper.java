package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.GuestbookMessageNotification;
import xyz.xuan.pojo.dto.GuestbookMessageReader;
import xyz.xuan.pojo.dto.admin.GuestbookMessageQueryDTO;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.pojo.vo.admin.GuestbookMessageDetailVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageListVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageReplyVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageVO;

import java.util.List;

/**
 * 留言板讨论、审核和回复通知的数据访问
 */
public interface GuestbookMessageMapper extends BaseMapper<GuestbookMessage> {

    /**
     * 分页查询读者可见的已通过主留言
     *
     * @param page   分页参数
     * @param reader 读者范围
     * @return 主留言分页结果
     */
    Page<GuestbookMessageVO> selectRootPage(Page<GuestbookMessageVO> page,
                                            @Param("reader") GuestbookMessageReader reader);

    /**
     * 按主留言范围批量查询本页回复
     *
     * @param rootIds 主留言 ID 列表
     * @param reader  读者范围
     * @return 各讨论内按发表顺序排列的回复
     */
    List<GuestbookMessageReplyVO> selectReplies(@Param("rootIds") List<Long> rootIds,
                                                @Param("reader") GuestbookMessageReader reader);

    /**
     * 按正文、审核状态和讨论范围查询后台留言
     *
     * @param page   分页参数
     * @param query  筛选条件
     * @param reader 管理员查看范围
     * @return 留言和回复分页结果
     */
    Page<GuestbookMessageListVO> selectMessagePage(Page<GuestbookMessageListVO> page,
                                                   @Param("query") GuestbookMessageQueryDTO query,
                                                   @Param("reader") GuestbookMessageReader reader);

    /**
     * 查询留言及同一讨论的主留言、直接目标正文
     *
     * @param id 留言或回复 ID
     * @return 详情和上下文
     */
    GuestbookMessageDetailVO selectMessageDetail(@Param("id") Long id);

    /**
     * 在开放且目标可见时写入免审回复
     *
     * @param reply  回复内容和直接目标，插入后回填 ID
     * @param reader 管理员查看范围
     * @return 插入行数
     */
    int insertReply(@Param("reply") GuestbookMessage reply, @Param("reader") GuestbookMessageReader reader);

    /**
     * 按同一讨论内的回复关系查询可删除分支
     *
     * @param ids    选中的留言或回复 ID
     * @param reader 管理员查看范围
     * @return 包含下级的去重 ID 列表
     */
    List<Long> selectBranchIds(@Param("ids") List<Long> ids, @Param("reader") GuestbookMessageReader reader);

    /**
     * 复核讨论和回复状态，查询直接被回复人的通知资料
     *
     * @param id 管理员回复 ID
     * @return 回复不可见或自回复时为空
     */
    GuestbookMessageNotification selectReplyNotification(@Param("id") Long id);
}
