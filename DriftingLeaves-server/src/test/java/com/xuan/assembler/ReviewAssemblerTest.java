package com.xuan.assembler;

import com.xuan.dto.ConversationQueryDTO;
import com.xuan.mapper.system.UserMapper;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.vo.discussion.ConversationVO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;

/**
 * 检查有序会话分页与断链处理，节点 ID 同时充当测试用的详情内容。
 */
class ReviewAssemblerTest {

    private final ReviewAssembler reviewAssembler = new ReviewAssembler(mock(UserMapper.class));

    /**
     * 只读取根和目标所在页，忽略不可达节点，按原查询顺序还原倒序返回的详情。
     */
    @Test
    void locatesTargetAndRestoresQueryOrder() {
        Map<Long, Long> parents = Map.of(2L, 1L, 3L, 1L, 4L, 2L, 5L, 3L, 6L, 99L);
        DiscussionTree<Long> tree = new DiscussionTree<>(List.of(1L, 2L, 6L, 3L, 5L, 4L),
                Function.identity(), parents::get);
        ConversationQueryDTO query = new ConversationQueryDTO();
        query.setPageSize(2);

        ConversationVO<Long> result = reviewAssembler.pageConversation(tree, 5L, 1L, query, ids -> {
            assertThat(ids).containsExactly(5L, 4L, 1L);
            return ids.reversed();
        }, Function.identity());

        assertThat(result.getRoot()).isEqualTo(1L);
        assertThat(result.getRecords()).containsExactly(5L, 4L);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getTotal()).isEqualTo(4L);
        assertThat(result.getTotalPages()).isEqualTo(2L);
    }

    /**
     * 目标父链成环时不能加载任何正文，接口仍返回对话不存在。
     */
    @Test
    void rejectsCycleBeforeReadingDetails() {
        Map<Long, Long> parents = Map.of(2L, 3L, 3L, 2L);
        DiscussionTree<Long> tree = new DiscussionTree<>(List.of(1L, 2L, 3L), Function.identity(), parents::get);
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> reviewAssembler.pageConversation(tree, 2L, 1L, new ConversationQueryDTO(),
                        ids -> {
                            throw new AssertionError("父链无效时不应查询详情");
                        }, Function.<Long>identity()))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
