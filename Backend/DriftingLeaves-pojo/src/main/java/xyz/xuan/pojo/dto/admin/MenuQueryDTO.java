package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 后台菜单树查询条件
 */
@Data
public class MenuQueryDTO {

    // 菜单标题或路由名
    @Size(max = 100)
    private String keyword;

    // 菜单状态，0 启用，1 禁用，空表示不限
    @Min(0)
    @Max(1)
    private Integer isDisable;

    /**
     * 去除关键字首尾空白
     *
     * @param keyword 菜单标题或路由名
     */
    public void setKeyword(String keyword) {
        this.keyword = StrUtil.trim(keyword, 0, Character::isWhitespace);
    }

    /**
     * 判断是否指定了菜单筛选条件
     *
     * @return 指定状态或关键字非空时返回 true
     */
    public boolean hasFilters() {
        if (isDisable != null) {
            return true;
        }
        return StrUtil.isNotEmpty(keyword);
    }
}
