package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

/**
 * 按用户记录申请日期和提交次数。
 * 删除友链不会返还申请次数。
 */
@Data
@TableName("blog_friend_link_quota")
public class BlogFriendLinkQuota {

    /**
     * 主键，提交友链申请的账号 ID
     */
    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    /**
     * 最近一次成功提交的上海自然日
     */
    private LocalDate submissionDate;

    /**
     * 该日成功提交次数
     */
    private Integer submissionCount;
}
