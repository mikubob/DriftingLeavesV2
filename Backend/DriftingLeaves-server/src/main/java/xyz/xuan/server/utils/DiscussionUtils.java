package xyz.xuan.server.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import xyz.xuan.pojo.vo.blog.DiscussionContentVO;
import xyz.xuan.pojo.vo.blog.DiscussionReplyVO;
import xyz.xuan.pojo.vo.blog.DiscussionVO;
import xyz.xuan.server.service.FileRecordService;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 组装博客评论和留言的回复列表与头像
 */
@Component
@RequiredArgsConstructor
public class DiscussionUtils {

    private final FileRecordService fileRecordService;

    /**
     * 保留查询返回的回复顺序，同一页的头像去重后批量签名
     *
     * @param roots   本页主评论或主留言
     * @param replies 本页可见的回复
     */
    public void fillRepliesAndAvatars(List<? extends DiscussionVO> roots, List<DiscussionReplyVO> replies) {
        Map<Long, List<DiscussionReplyVO>> repliesByRoot = replies.stream()
                .collect(Collectors.groupingBy(DiscussionReplyVO::getRootId));
        for (DiscussionVO root : roots) {
            root.setReplies(repliesByRoot.getOrDefault(root.getId(), List.of()));
        }

        List<DiscussionContentVO> entries = new ArrayList<>(roots);
        entries.addAll(replies);
        List<String> avatarKeys = entries.stream()
                .map(DiscussionContentVO::getAvatar)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, String> avatarUrls = fileRecordService.getImageUrls(avatarKeys);
        for (DiscussionContentVO entry : entries) {
            if (entry.getAvatar() != null) {
                entry.setAvatar(avatarUrls.get(entry.getAvatar()));
            }
        }
    }
}
