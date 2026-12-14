package net.luversof.api.board;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import net.luversof.GeneralTest;
import net.luversof.api.board.domain.BoardArticleComment;
import net.luversof.api.board.domain.BoardArticleCommentCount;
import net.luversof.api.board.repository.BoardArticleCommentRepository;
import net.luversof.api.board.service.BoardArticleCommentService;
import net.luversof.api.board.service.BoardArticleService;
import net.luversof.api.board.service.BoardService;

/** 여러 글의 댓글 수를 한 번에 센다. 새 게시판에 글과 댓글을 만들고 롤백한다. */
@Transactional(transactionManager = "boardTransactionManager")
class BoardArticleCommentRepositoryTest implements GeneralTest {

  @Autowired private BoardService boardService;

  @Autowired private BoardArticleService boardArticleService;

  @Autowired private BoardArticleCommentService boardArticleCommentService;

  @Autowired private BoardArticleCommentRepository boardArticleCommentRepository;

  private void comment(UUID boardArticleId) {
    var comment = new BoardArticleComment();
    comment.setBoardArticleId(boardArticleId);
    comment.setUserId(UUID.randomUUID());
    comment.setContent("댓글");
    boardArticleCommentService.save(comment);
  }

  @Test
  void 글마다_댓글_수를_센다() {
    var board = BoardTest.newBoard(boardService);
    var two = BoardArticleTest.newArticle(boardArticleService, board, "댓글 둘");
    var one = BoardArticleTest.newArticle(boardArticleService, board, "댓글 하나");
    comment(two.getId());
    comment(two.getId());
    comment(one.getId());

    List<BoardArticleCommentCount> counts =
        boardArticleCommentRepository.countByBoardArticleIds(List.of(two.getId(), one.getId()));

    assertThat(counts)
        .extracting(BoardArticleCommentCount::getBoardArticleId, c -> c.getCount())
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(two.getId(), 2L),
            org.assertj.core.groups.Tuple.tuple(one.getId(), 1L));
  }
}
