package xyz.xuan.pojo.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 带关键字的分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class KeywordPageQuery extends PageQuery {

    // 搜索关键字，空白表示不限
    @Size(max = 100)
    private String keyword;

    /**
     * 去除关键字首尾空白后校验长度
     *
     * @param keyword 搜索关键字
     */
    public void setKeyword(String keyword) {
        this.keyword = StrUtil.trim(keyword, 0, Character::isWhitespace);
    }

    /**
     * 转义 LIKE 特殊字符，通配符由查询语句添加
     *
     * @return 按字面匹配的关键字，未填写时返回空串
     */
    public String getLikeKeyword() {
        return StrUtil.nullToEmpty(keyword)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
