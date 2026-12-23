package com.xuan.vo;

import com.xuan.entity.BlogTag;

import java.time.LocalDateTime;

/**
 * 后台标签详情。
 */
public record AdminTagVO(String tagId, String tagName, String slug, LocalDateTime createTime, LocalDateTime updateTime) {

    /**
     * 将标签实体转换为后台标签详情。
     *
     * @param tag 标签实体
     * @return 后台标签详情
     */
    public static AdminTagVO from(BlogTag tag) {
        return new AdminTagVO(tag.getTagId().toString(), tag.getTagName(), tag.getSlug(),
                tag.getCreateTime(), tag.getUpdateTime());
    }
}
