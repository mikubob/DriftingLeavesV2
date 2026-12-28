package com.xuan.mapper.interaction;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.discussion.AdminMessageQueryDTO;
import com.xuan.entity.interaction.BlogMessage;
import com.xuan.vo.discussion.OwnMessageVO;
import com.xuan.vo.stats.PreviewVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 留言及回复 Mapper。
 */
@Mapper
public interface MessageMapper extends BaseMapper<BlogMessage> {

    /**
     * 联查留言署名、直接回复对象及子回复标记。
     *
     * @param page 列表分页，对话按 ID 读取时为空
     * @param messageQueryDTO 列表筛选条件，按 ID 读取时为空
     * @param messageIds 对话根和当前页 ID，列表查询时为空
     * @return 当前范围内的留言详情
     */
    List<OwnMessageVO> selectMessageReviews(
            Page<OwnMessageVO> page,
            @Param("messageQueryDTO") AdminMessageQueryDTO messageQueryDTO,
            @Param("messageIds") List<Long> messageIds);

    /**
     * 分页读取待审留言，提醒模式只读取 ID 和时间。
     *
     * @param page 队列或提醒窗口
     * @param preview 是否查询署名和摘要
     * @return 最新的待审留言在前
     */
    List<PreviewVO> selectPendingMessages(Page<PreviewVO> page,
                                          @Param("preview") boolean preview);
}
