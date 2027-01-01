package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import xyz.xuan.pojo.enums.IconTypeEnum;

/**
 * 社交链接和技能共用的图标设置
 */
@Data
public class IconDTO {

    // 图标类型，1 内置图标，2 自定义图片
    @NotNull
    @Min(1)
    @Max(2)
    private Integer iconType;

    // 内置图标名称或图标对象键
    @NotBlank
    @Size(max = 512)
    private String icon;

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
}
