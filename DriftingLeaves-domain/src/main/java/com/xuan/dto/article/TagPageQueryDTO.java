package com.xuan.dto.article;

import com.xuan.dto.page.KeywordPageQueryDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 按关键词分页查询后台标签。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class TagPageQueryDTO extends KeywordPageQueryDTO {
}
