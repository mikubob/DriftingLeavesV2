package xyz.xuan.common.result;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.Data;

import java.util.List;

/**
 * 统一分页结果
 *
 * @param <T> 当前页记录类型
 */
@Data
public class PageResult<T> {

    // 符合查询条件的总条数
    private final long total;

    // 当前页记录，空页返回空数组
    private final List<T> rows;

    /**
     * 按原顺序保存当前页记录，记录列表为 null 时使用空列表
     *
     * @param total 符合查询条件的总条数
     * @param rows  当前页记录
     */
    public PageResult(long total, List<T> rows) {
        this.total = total;
        if (rows == null) {
            this.rows = List.of();
        } else {
            this.rows = List.copyOf(rows);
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
