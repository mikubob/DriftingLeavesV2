package xyz.xuan.pojo.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 两端共用的文章评论回复正文
 */
@Data
public class ArticleCommentReplyDTO {

    // 评论或回复正文
    @NotBlank
    @Size(max = 2000)
    private String content;

    /**
     * 去除正文首尾空白后校验长度
     *
     * @param content 评论或回复正文
     */
    public void setContent(String content) {
        this.content = StrUtil.trim(content, 0, Character::isWhitespace);
    }
}
