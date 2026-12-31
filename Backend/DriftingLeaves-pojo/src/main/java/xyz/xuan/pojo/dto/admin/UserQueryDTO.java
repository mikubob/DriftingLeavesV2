package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.PageQuery;

/**
 * 用户分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQueryDTO extends PageQuery {

    // 用户名、昵称或邮箱
    @Size(max = 100)
    private String keyword;

    // 用户状态，1 启用，0 禁用，空表示不限
    @Min(0)
    @Max(1)
    private Integer status;

    // 已关联的角色 ID，含停用角色
    @Positive
    private Long roleId;

    /**
     * 去除关键字首尾空白
     *
     * @param keyword 用户名、昵称或邮箱
     */
    public void setKeyword(String keyword) {
        if (keyword != null) {
            keyword = keyword.strip();
        }
        this.keyword = keyword;
    }
}
