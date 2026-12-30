package xyz.xuan.common.result;

import com.baomidou.mybatisplus.core.metadata.IPage;

import java.util.List;

/**
 * 统一分页结果
 *
 * @param total 符合条件的总条数
 * @param rows  当前页记录
 * @param <T>   记录类型
 */
public record PageResult<T>(long total, List<T> rows) {

    /**
     * 空页统一返回空数组
     */
    public PageResult {
        if (rows == null) {
            rows = List.of();
        } else {
            rows = List.copyOf(rows);
        }
    }

    /**
     * 提取 MyBatis-Plus 分页结果
     *
     * @param page 分页对象
     * @param <T>  记录类型
     * @return 统一分页结果
     */
    public static <T> PageResult<T> from(IPage<T> page) {
        return new PageResult<>(page.getTotal(), page.getRecords());
    }
}
