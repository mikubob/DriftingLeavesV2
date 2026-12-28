package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.media.MusicFormDTO;
import com.xuan.dto.media.MusicQueryDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.media.IMusicService;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.media.AdminTrackVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端曲目接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/music")
@RequiredArgsConstructor
public class AdminMusicController {

    private final IMusicService musicService;

    /**
     * 分页查询后台曲目
     *
     * @param musicQueryDTO 曲目筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    @GetMapping
    @SaCheckPermission("blog:music:query")
    public Result<IPage<AdminTrackVO>> pageMusicTracks(@Valid @ModelAttribute MusicQueryDTO musicQueryDTO) {
        log.debug("分页查询后台曲目，页码={}，每页条数={}", musicQueryDTO.getPage(), musicQueryDTO.getPageSize());
        return Result.ok(musicService.pageMusicTracks(musicQueryDTO));
    }

    /**
     * 新增曲目
     *
     * @param musicFormDTO 曲目表单
     * @return 含新 ID 的曲目
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("blog:music:create")
    @OperationLog(value = OperationType.CREATE, target = "blog:music", targetId = "#result.data.musicId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<AdminTrackVO> addMusicTrack(@Valid @RequestBody MusicFormDTO musicFormDTO) {
        AdminTrackVO music = musicService.addMusicTrack(musicFormDTO);
        log.info("新增曲目成功，曲目 ID={}", music.getMusicId());
        return Result.ok(music);
    }

    /**
     * 修改曲目
     *
     * @param musicId 曲目 ID
     * @param musicFormDTO 曲目表单
     * @return 修改后的曲目
     */
    @PutMapping("/{musicId}")
    @SaCheckPermission("blog:music:update")
    @OperationLog(value = OperationType.UPDATE, target = "blog:music", targetId = "#musicId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<AdminTrackVO> updateMusicTrack(
            @PathVariable Long musicId,
            @Valid @RequestBody MusicFormDTO musicFormDTO) {
        AdminTrackVO music = musicService.updateMusicTrack(musicId, musicFormDTO);
        log.info("修改曲目成功，曲目 ID={}", musicId);
        return Result.ok(music);
    }

    /**
     * 批量修改曲目状态
     *
     * @param musicStatusDTO 曲目 ID 列表和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("blog:music:update")
    @OperationLog(value = OperationType.STATUS, target = "blog:music", targetId = "#musicStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateMusicStatus(@Valid @RequestBody BinaryStatusDTO musicStatusDTO) {
        musicService.batchUpdateMusicStatus(musicStatusDTO.getIds(), musicStatusDTO.getStatus());
        log.info("批量修改曲目状态成功，数量={}，状态={}", musicStatusDTO.getIds().size(), musicStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 查询曲目完整顺序
     *
     * @return 包含所有状态的排序列表
     */
    @GetMapping("/order")
    @SaCheckPermission({"blog:music:query", "blog:music:update"})
    public Result<List<OrderItemVO>> getMusicOrder() {
        log.debug("查询曲目完整顺序");
        return Result.ok(musicService.getMusicOrder());
    }

    /**
     * 保存曲目完整顺序
     *
     * @param musicOrderDTO 全部记录的目标顺序
     * @return 操作结果
     */
    @PutMapping("/order")
    @SaCheckPermission("blog:music:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "blog:music", targetId = "#musicOrderDTO.ids")
    public Result<Void> updateMusicOrder(@Valid @RequestBody IdListDTO musicOrderDTO) {
        musicService.updateMusicOrder(musicOrderDTO.getIds());
        log.info("保存曲目排序成功，数量={}", musicOrderDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量删除曲目
     *
     * @param musicIds 所选曲目 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("blog:music:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:music", targetId = "#musicIds")
    public Result<Void> batchDeleteMusicTracks(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> musicIds) {
        musicService.batchDeleteMusicTracks(musicIds);
        log.info("批量删除曲目成功，数量={}", musicIds.size());
        return Result.ok(null);
    }
}
