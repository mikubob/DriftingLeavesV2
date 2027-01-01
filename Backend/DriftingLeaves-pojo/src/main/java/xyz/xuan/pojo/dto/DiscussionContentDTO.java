package xyz.xuan.pojo.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 评论、留言和回复共用的正文
 */
@Data
public class DiscussionContentDTO {

    // 发言正文
    @NotBlank
    @Size(max = 2000)
    private String content;

    /**
     * 去除正文首尾空白后校验长度
     *
     * @param content 发言正文
     */
    public void setContent(String content) {
        this.content = StrUtil.trim(content, 0, Character::isWhitespace);
    }
}
