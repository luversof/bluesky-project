package net.luversof.api.board;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import net.luversof.GeneralTest;
import net.luversof.api.board.domain.Board;
import net.luversof.api.board.domain.BoardArticle;
import net.luversof.api.board.service.BoardArticleService;
import net.luversof.api.board.service.BoardService;

/** 게시글 생성 · 조회 · 목록 · 수정. 테스트마다 새 게시판에 쓰고 롤백한다. */
@Transactional(transactionManager = "boardTransactionManager")
class BoardArticleTest implements GeneralTest {

  @Autowired private BoardService boardService;

  @Autowired private BoardArticleService boardArticleService;

  static BoardArticle newArticle(
      BoardArticleService boardArticleService, Board board, String title) {
    var boardArticle = new BoardArticle();
    boardArticle.setBoardId(board.getId());
    boardArticle.setUserId(UUID.randomUUID());
    boardArticle.setTitle(title);
    boardArticle.setContent("내용");
    return boardArticleService.save(boardArticle);
  }

  @Test
  void 만든_게시글을_id_로_찾는다() {
    var board = BoardTest.newBoard(boardService);
    var article = newArticle(boardArticleService, board, "제목");

    assertThat(boardArticleService.findById(article.getId()))
        .hasValueSatisfying(found -> assertThat(found.getTitle()).isEqualTo("제목"));
  }

  @Test
  void 게시판_alias_로_그_게시판의_글만_나온다() {
    var board = BoardTest.newBoard(boardService);
    var other = BoardTest.newBoard(boardService);
    newArticle(boardArticleService, board, "이 게시판");
    newArticle(boardArticleService, other, "다른 게시판");

    var page =
        boardArticleService.findByAlias(
            board.getAlias(), PageRequest.of(0, 20, Sort.by("id").descending()));

    assertThat(page.getContent()).extracting(BoardArticle::getTitle).containsExactly("이 게시판");
  }

  @Test
  void 게시글을_고친다() {
    var board = BoardTest.newBoard(boardService);
    var article = newArticle(boardArticleService, board, "제목");
    article.setTitle("수정된 제목");
    article.setContent("수정된 내용");

    var result = boardArticleService.update(article);

    assertThat(result.getTitle()).isEqualTo("수정된 제목");
    assertThat(result.getContent()).isEqualTo("수정된 내용");
  }
}
