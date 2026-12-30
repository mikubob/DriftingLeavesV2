package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.PageQuery;

/**
 * 动作权限分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PermissionQueryDTO extends PageQuery {

    // 权限码或说明
    @Size(max = 100)
    private String keyword;

    // 所属菜单 ID
    @Positive
    private Long menuId;

    // 1 启用，0 禁用，空值查全部
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 去除关键字首尾空白
     *
     * @param keyword 权限码或说明
     */
    public void setKeyword(String keyword) {
        if (keyword != null) {
            this.keyword = keyword.strip();
        }
    }

    /**
     * 判断是否按条件搜索权限
     *
     * @return 是否指定了分页以外的筛选条件
     */
    public boolean hasFilters() {
        if (menuId != null || status != null) {
            return true;
        }
        return keyword != null && !keyword.isEmpty();
    }
}
