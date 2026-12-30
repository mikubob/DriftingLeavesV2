package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理菜单树查询条件
 */
@Data
public class MenuQueryDTO {

    // 菜单标题或路由名
    @Size(max = 100)
    private String keyword;

    // 0 启用，1 禁用，空值查全部
    @Min(0)
    @Max(1)
    private Integer isDisable;

    /**
     * 去除关键字首尾空白
     *
     * @param keyword 菜单标题或路由名
     */
    public void setKeyword(String keyword) {
        if (keyword != null) {
            this.keyword = keyword.strip();
        }
    }

    /**
     * 判断是否按条件搜索菜单
     *
     * @return 是否指定了有效筛选条件
     */
    public boolean hasFilters() {
        if (isDisable != null) {
            return true;
        }
        return keyword != null && !keyword.isEmpty();
    }
}
