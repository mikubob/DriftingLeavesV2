package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.entity.Visitor;

/**
 * 后台访客分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class VisitorQueryDTO extends PageQuery {

    // 访客 ID
    @Positive
    private Long visitorId;

    // 浏览器持久化的随机 UUID
    @Pattern(regexp = Visitor.VISITOR_KEY_PATTERN)
    private String visitorKey;

    /**
     * 去除标识首尾空白，空值不参与筛选
     *
     * @param visitorKey 浏览器标识
     */
    public void setVisitorKey(String visitorKey) {
        this.visitorKey = StrUtil.emptyToNull(StrUtil.trim(visitorKey));
    }
}
