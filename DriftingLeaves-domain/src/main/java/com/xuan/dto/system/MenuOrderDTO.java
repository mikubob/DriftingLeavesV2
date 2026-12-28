package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuan.dto.IdListDTO;
import com.xuan.utils.IdUtil;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 菜单排序参数类，提交同一父节点下的完整顺序，包含隐藏和停用的节点。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MenuOrderDTO extends IdListDTO {

    /**
     * 本次排序的父节点ID，根级排序时显式传入 null
     */
    private final Long parentId;

    /**
     * 显式指定排序层级，避免漏传父节点时误排根级。
     *
     * @param parentId 父节点 ID，根级传 null
     */
    @JsonCreator
    public MenuOrderDTO(@JsonProperty(value = "parentId", required = true) String parentId) {
        this.parentId = parentId == null ? null : IdUtil.parseId(parentId);
    }
}
