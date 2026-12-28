package com.xuan.config;

import com.xuan.dto.IdListDTO;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

import java.beans.PropertyEditorSupport;
import java.util.Arrays;
import java.util.List;

/**
 * 路径和查询中的 Long 均为主键，分页、状态等普通数值继续使用各自的类型。
 */
@ControllerAdvice
public class DecimalIdBinder {

    /**
     * 每次绑定独立创建编辑器，防止非法 ID 在转换失败后被默认数字编辑器重新接受。
     *
     * @param binder 当前请求的参数绑定器
     */
    @InitBinder
    public void bindDecimalIds(WebDataBinder binder) {
        binder.registerCustomEditor(Long.class, new PropertyEditorSupport() {
            /**
             * 与表单中的单个 ID 和批量 ID 共用十进制规则。
             *
             * @param text 原始 ID 文本
             */
            @Override
            public void setAsText(String text) {
                setValue(IdListDTO.parseId(text));
            }
        });
    }

    /**
     * 批量查询参数会直接走集合转换，须在拆分前保留前导零和空项供校验。
     *
     * @param binder 名为 ids 的请求参数绑定器
     */
    @InitBinder("ids")
    public void bindIdList(WebDataBinder binder) {
        binder.registerCustomEditor(List.class, new PropertyEditorSupport() {
            /**
             * 保留末尾空项，避免误删只提交了一部分 ID 的批次。
             *
             * @param text 逗号分隔的 ID
             */
            @Override
            public void setAsText(String text) {
                setValue(text.split(",", -1));
            }

            /**
             * 重复的查询参数由容器直接传入数组，也要逐项校验。
             *
             * @param value 原始参数数组或已绑定的结果
             */
            @Override
            public void setValue(Object value) {
                if (value instanceof String[] ids) {
                    super.setValue(IdListDTO.parseIds(Arrays.asList(ids)));
                } else {
                    super.setValue(value);
                }
            }
        });
    }
}
