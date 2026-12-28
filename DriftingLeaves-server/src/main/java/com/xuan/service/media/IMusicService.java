package com.xuan.service.media;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.media.MusicFormDTO;
import com.xuan.dto.media.MusicQueryDTO;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.media.AdminTrackVO;

import java.util.List;

/**
 * 管理全站曲目和展示顺序。
 */
public interface IMusicService {

    /**
     * 分页查询后台曲库，查询结果包含隐藏曲目。
     *
     * @param musicQueryDTO 曲库筛选条件
     * @return 当前页的曲目
     */
    IPage<AdminTrackVO> pageMusicTracks(MusicQueryDTO musicQueryDTO);

    /**
     * 新增独立曲目，可以和其他曲目共用音频。
     *
     * @param musicFormDTO 曲目表单
     * @return 含新 ID 和覆盖项的生效值
     */
    AdminTrackVO addMusicTrack(MusicFormDTO musicFormDTO);

    /**
     * 修改曲目。省略覆盖项时保留原设置，传空列表恢复本站音频默认值。
     *
     * @param musicId 曲目 ID
     * @param musicFormDTO 曲目表单
     * @return 当前曲目的生效值
     */
    AdminTrackVO updateMusicTrack(Long musicId, MusicFormDTO musicFormDTO);

    /**
     * 批量显隐，展示时按保存的地址复核原文件及附件。
     *
     * @param musicIds 所选曲目
     * @param status 0 隐藏，1 展示
     */
    void batchUpdateMusicStatus(List<Long> musicIds, Integer status);

    /**
     * 查询全部曲目的展示顺序，需要同时具备查询和修改权限。
     *
     * @return 包含隐藏项的当前顺序
     */
    List<OrderItemVO> getMusicOrder();

    /**
     * 按提交顺序从零重排，写入前后核对全量集合。
     *
     * @param musicIds 含隐藏曲目的完整顺序
     */
    void updateMusicOrder(List<Long> musicIds);

    /**
     * 只移出曲库，保留音频、解析记录和派生附件。
     *
     * @param musicIds 曲目 ID 列表
     */
    void batchDeleteMusicTracks(List<Long> musicIds);
}
