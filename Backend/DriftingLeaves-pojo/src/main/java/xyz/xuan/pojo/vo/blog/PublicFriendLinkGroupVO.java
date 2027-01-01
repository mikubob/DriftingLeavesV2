package xyz.xuan.pojo.vo.blog;

import lombok.Data;

import java.util.List;

/**
 * 博客友链分组和组内可见友链
 */
@Data
public class PublicFriendLinkGroupVO {

    // 分组 ID，未分组时为空
    private Long groupId;

    // 分组名称，未分组时显示“未分组”
    private String groupName;

    // 已审核通过且可见的友链
    private List<PublicFriendLinkVO> links;
}
