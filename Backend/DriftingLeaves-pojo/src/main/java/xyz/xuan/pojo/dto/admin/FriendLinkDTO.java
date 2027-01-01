package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.FriendLinkSiteDTO;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.utils.UrlUtils;

/**
 * 后台新增和编辑友链表单
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FriendLinkDTO extends FriendLinkSiteDTO {

    // 友链 Logo 对象键或外部图片地址
    @Size(max = 2048)
    private String logo;

    // 分组 ID，空表示未分组
    @Positive
    private Long groupId;

    /**
     * 对象键须位于友链目录，登记用途由业务层核对
     *
     * @return Logo 是否为空或符合地址格式
     */
    @AssertTrue
    public boolean isLogoValid() {
        if (StrUtil.isBlank(logo)) {
            return true;
        }
        String value = logo.strip();
        return value.startsWith(UploadEnum.LINK_LOGO.getDirectory() + "/") || UrlUtils.isHttpUrl(value);
    }
}
