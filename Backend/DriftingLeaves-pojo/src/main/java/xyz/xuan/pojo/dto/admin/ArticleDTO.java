package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import xyz.xuan.pojo.enums.ArticleTypeEnum;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 新建文章和编辑稿件共用的表单
 */
@Data
public class ArticleDTO {

    // 文章标题
    @NotBlank
    @Size(max = 255)
    private String title;

    // 文章网址别名
    @NotBlank
    @Size(max = 191)
    @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*")
    private String slug;

    // 摘要，空表示清除
    @Size(max = 500)
    private String summary;

    // 封面对象键，空表示清除
    @Size(max = 512)
    private String cover;

    // 分类 ID，空表示未分类
    @Positive
    private Long categoryId;

    // 全量标签 ID，空列表表示无标签
    @NotNull
    private List<@NotNull @Positive Long> tagIds;

    // 类型，1 原创，2 转载，3 翻译
    @NotNull
    @Min(1)
    @Max(3)
    private Integer articleType;

    // 转载或翻译时的原作者
    @Size(max = 128)
    private String originalAuthor;

    // 转载或翻译时的原文链接
    @Size(max = 2048)
    private String sourceUrl;

    // 阅读范围，0 公开，1 登录可见，2 私密
    @NotNull
    @Min(0)
    @Max(2)
    private Integer visibility;

    // 0 关闭评论，1 允许评论
    @NotNull
    @Min(0)
    @Max(1)
    private Integer allowComment;

    // Markdown 原文，保留排版空白
    @NotBlank
    private String contentMd;

    // 0 保存草稿，1 提交本人稿件审核
    @NotNull
    @Min(0)
    @Max(1)
    private Integer submit;

    /**
     * 按 UTF-8 编码后的字节数限制正文大小
     *
     * @return 正文是否不超过 1 MB
     */
    @AssertTrue
    public boolean isContentSizeValid() {
        return contentMd == null || contentMd.getBytes(StandardCharsets.UTF_8).length <= 1024 * 1024;
    }

    /**
     * 转载和翻译须填写完整来源，原文链接仅允许 HTTP 或 HTTPS
     *
     * @return 来源是否有效
     */
    @AssertTrue
    public boolean isSourceValid() {
        if (articleType != null && articleType != ArticleTypeEnum.ORIGINAL.getCode()) {
            if (StrUtil.isBlank(originalAuthor) || StrUtil.isBlank(sourceUrl)) {
                return false;
            }
        }
        if (StrUtil.isBlank(sourceUrl)) {
            return true;
        }
        try {
            URI address = new URI(sourceUrl.strip());
            if (address.getHost() == null || address.getPort() > 65535) {
                return false;
            }
            return StrUtil.equalsAnyIgnoreCase(address.getScheme(), "http", "https");
        } catch (URISyntaxException exception) {
            return false;
        }
    }
}
