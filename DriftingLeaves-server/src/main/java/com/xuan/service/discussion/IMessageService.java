package com.xuan.service.discussion;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.AdminMessageQueryDTO;
import com.xuan.dto.ConversationQueryDTO;
import com.xuan.dto.MessageReplyDTO;
import com.xuan.entity.interaction.BlogMessage;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.vo.discussion.ConversationVO;
import com.xuan.vo.discussion.OwnMessageVO;

import java.util.List;

/**
 * 全站留言审核服务。
 */
public interface IMessageService {

    /**
     * 分页查询全站留言，需全站查询权。时间筛选包含起点，不含终点。
     *
     * @param messageQueryDTO 留言筛选条件和分页参数
     * @return 最新的留言在前，未匹配时返回空页
     */
    Page<OwnMessageVO> pageMessages(AdminMessageQueryDTO messageQueryDTO);

    /**
     * 凭全站查询权定位留言对话，根留言不占回复页名额。
     *
     * @param messageId 目标留言 ID
     * @param conversationQueryDTO 回复分页参数，省略页码时定位目标
     * @return 根留言和一页回复
     */
    ConversationVO<OwnMessageVO> getMessageConversation(Long messageId, ConversationQueryDTO conversationQueryDTO);

    /**
     * 凭全站审核权批量审核留言，移动端还需全站查询权。父子可一起通过，仍有未通过的祖先时整批回滚。
     * 只有实际转为通过的回复才在提交后检查是否需要发信。
     *
     * @param messageIds 非空且互不重复的留言 ID 列表
     * @param status 审核结果，1 通过、2 驳回
     */
    void batchReviewMessages(List<Long> messageIds, Integer status);

    /**
     * 凭全站删除权删除留言及其全部回复，所选目标有缺失时整批回滚。
     *
     * @param messageIds 非空且互不重复的留言 ID 列表
     */
    void batchDeleteMessages(List<Long> messageIds);

    /**
     * 凭全站审核权回复留言，移动端还需全站查询权。留言板须开启，父链须全部通过，回复沿用父链的私密限制。
     *
     * @param messageId 直接回复的留言 ID
     * @param messageReplyDTO 正文、格式与通知选择
     * @return 以当前账号署名的新回复
     */
    OwnMessageVO replyMessage(Long messageId, MessageReplyDTO messageReplyDTO);

    /**
     * 只查询关系和审核、通知所需字段，不读取私密正文。
     *
     * @param messages 已限定范围的目标留言
     * @return 按时间和 ID 排序的会话树，未选留言时返回空树
     */
    DiscussionTree<BlogMessage> loadMessageThreads(List<BlogMessage> messages);
}
