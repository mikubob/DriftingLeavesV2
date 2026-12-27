package com.xuan.dto.article;

import com.xuan.dto.page.KeywordPageQueryDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 标签查询参数类 - 按关键词分页查询后台标签。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class TagPageQueryDTO extends KeywordPageQueryDTO {
}
