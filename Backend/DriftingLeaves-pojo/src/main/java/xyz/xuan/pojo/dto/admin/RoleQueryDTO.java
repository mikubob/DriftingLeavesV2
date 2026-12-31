package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.PageQuery;

/**
 * 角色分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RoleQueryDTO extends PageQuery {

    // 角色名称或标识
    @Size(max = 100)
    private String keyword;

    // 角色状态，1 启用，0 禁用，空表示不限
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 去除关键字首尾空白
     *
     * @param keyword 角色名称或标识
     */
    public void setKeyword(String keyword) {
        if (keyword != null) {
            keyword = keyword.strip();
        }
        this.keyword = keyword;
    }

    /**
     * 判断是否指定了角色筛选条件
     *
     * @return 指定状态或关键字非空时返回 true
     */
    public boolean hasFilters() {
        if (status != null) {
            return true;
        }
        return keyword != null && !keyword.isEmpty();
    }
}
