package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 博客讨论的主记录及其可见回复
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DiscussionVO extends DiscussionContentVO {

    // 各级回复，按发表时间和 ID 升序平铺
    private List<DiscussionReplyVO> replies;
}
