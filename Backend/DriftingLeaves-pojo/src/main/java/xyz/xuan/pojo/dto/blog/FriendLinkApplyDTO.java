package xyz.xuan.pojo.dto.blog;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.FriendLinkSiteDTO;
import xyz.xuan.pojo.utils.UrlUtils;

/**
 * 博客友链申请表单
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FriendLinkApplyDTO extends FriendLinkSiteDTO {

    // 外部 Logo 地址
    @Size(max = 2048)
    private String logo;

    /**
     * 申请人只能提供 HTTP(S) 图片地址
     *
     * @return Logo 是否为空或有效外链
     */
    @AssertTrue
    public boolean isLogoValid() {
        return StrUtil.isBlank(logo) || UrlUtils.isHttpUrl(logo.strip());
    }
}
