package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.xuan.utils.IdUtil;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 友链保存参数。
 */
@Getter
@RequiredArgsConstructor(onConstructor_ = @JsonCreator)
public class AdminLinkDTO {

    /**
     * 友链名称
     */
    @NotBlank
    @Size(max = 100)
    private final String linkName;

    /**
     * 友站地址
     */
    @NotBlank
    @Size(max = 2048)
    private final String url;

    /**
     * 公开头像
     */
    @Size(max = 2048)
    private final String avatar;

    /**
     * 友站简介
     */
    @Size(max = 255)
    private final String description;

    /**
     * 排序值
     */
    @NotNull
    private final Integer sortOrder;

    /**
     * 友链状态，0 待审核，1 展示，2 驳回或下架
     */
    @NotNull
    @Min(0)
    @Max(2)
    private final Integer status;

    /**
     * 申请人 ID，显式提交 null 时解绑
     */
    private Long applicantId;

    /**
     * 区分省略和主动解绑，不接受客户端直接设置标记。
     */
    @Getter(AccessLevel.NONE)
    private boolean applicantSpecified;

    /**
     * 判断编辑时是否需要处理绑定。
     *
     * @return 显式传入 null 也返回 true
     */
    public boolean hasApplicantId() {
        return applicantSpecified;
    }

    /**
     * 记录是否提交了申请人，编辑省略时保留已有绑定。
     *
     * @param applicantId 新的账号 ID 字符串或 null
     */
    public void setApplicantId(String applicantId) {
        applicantSpecified = true;
        this.applicantId = applicantId == null ? null : IdUtil.parseId(applicantId);
    }
}
