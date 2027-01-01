package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.lang.Validator;
import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import xyz.xuan.pojo.enums.IconTypeEnum;
import xyz.xuan.pojo.enums.SocialActionTypeEnum;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * 新增或编辑站长社交链接
 */
@Data
public class SocialLinkDTO {

    // 链接名称
    @NotBlank
    @Size(max = 64)
    private String name;

    // 图标类型，1 内置图标，2 自定义图片
    @NotNull
    @Min(1)
    @Max(2)
    private Integer iconType;

    // 内置图标名称或图标对象键
    @NotBlank
    @Size(max = 512)
    private String icon;

    // 动作类型，1 网址，2 邮箱，3 二维码，4 复制账号
    @NotNull
    @Min(1)
    @Max(4)
    private Integer actionType;

    // 网址、公开邮箱、二维码对象键或账号文本
    @NotBlank
    @Size(max = 2048)
    private String actionValue;

    /**
     * 内置图标仅接受名称，具体可选项由前端提供
     *
     * @return 图标名称格式是否正确
     */
    @AssertTrue
    public boolean isIconValid() {
        if (iconType == null || icon == null || iconType != IconTypeEnum.BUILT_IN.getCode()) {
            return true;
        }
        return icon.strip().matches("[A-Za-z0-9][A-Za-z0-9_-]*");
    }

    /**
     * 网址须包含有效主机，邮箱只接受纯地址
     *
     * @return 动作值格式是否正确
     */
    @AssertTrue
    public boolean isActionValueValid() {
        if (actionType == null || actionValue == null) {
            return true;
        }
        String value = actionValue.strip();
        if (actionType == SocialActionTypeEnum.SEND_EMAIL.getCode()) {
            return Validator.isEmail(value);
        }
        if (actionType != SocialActionTypeEnum.OPEN_URL.getCode()) {
            return true;
        }

        try {
            URI address = new URI(value);
            if (address.getHost() == null || address.getPort() > 65535) {
                return false;
            }
            return StrUtil.equalsAnyIgnoreCase(address.getScheme(), "http", "https");
        } catch (URISyntaxException exception) {
            return false;
        }
    }
}
