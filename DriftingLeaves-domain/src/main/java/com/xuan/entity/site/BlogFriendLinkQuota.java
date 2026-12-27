package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 友链申请额度实体类 - 按用户记录申请日期和提交次数。
 * 对应数据库表 {@code blog_friend_link_quota}。删除友链不会返还申请次数。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_friend_link_quota")
public class BlogFriendLinkQuota implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，提交友链申请的账号ID
     */
    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    /**
     * 最近一次成功提交的上海自然日
     */
    @TableField("submission_date")
    private LocalDate submissionDate;

    /**
     * 该日成功提交次数
     */
    @TableField("submission_count")
    private Integer submissionCount;
}
