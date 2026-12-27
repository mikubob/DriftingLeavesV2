package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuan.dto.IdListDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * <p>
 * 菜单排序参数类 - 提交同一父节点下的完整顺序，包含隐藏和停用的节点。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MenuOrderDTO extends IdListDTO {

    /**
     * 本次排序的父节点ID，根级排序时显式传入null
     */
    private final Long parentId;

    /**
     * 显式指定排序层级，避免漏传父节点时误排根级。
     *
     * @param parentId 父节点 ID，根级传 null
     */
    @JsonCreator
    public MenuOrderDTO(@JsonProperty(value = "parentId", required = true) Object parentId) {
        this.parentId = MenuUpdateDTO.parseId(parentId);
    }

    /**
     * 排序只接受父节点和完整的同级 ID 列表。
     *
     * @param field 字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("菜单排序不支持该字段");
    }
}
