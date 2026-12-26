package com.xuan.dto.article;

import com.xuan.dto.page.KeywordPageQueryDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 后台标签分页查询参数。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class TagPageQueryDTO extends KeywordPageQueryDTO {
}
