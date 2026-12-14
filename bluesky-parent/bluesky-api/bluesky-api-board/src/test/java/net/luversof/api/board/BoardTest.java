package net.luversof.api.board;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import net.luversof.GeneralTest;
import net.luversof.api.board.domain.Board;
import net.luversof.api.board.service.BoardService;

/** 게시판 생성 · 조회 · 수정. 매번 새 alias 로 만들고 끝나면 롤백한다(실제 DB 에 남기지 않는다). */
@Transactional(transactionManager = "boardTransactionManager")
class BoardTest implements GeneralTest {

  @Autowired private BoardService boardService;

  static Board newBoard(BoardService boardService) {
    var board = new Board();
    // alias 칸은 15자
    board.setAlias("t" + UUID.randomUUID().toString().substring(0, 13));
    var jsonConfig = new HashMap<String, Object>();
    jsonConfig.put("key1", "value1");
    board.setJsonConfig(jsonConfig);
    return boardService.create(board);
  }

  @Test
  void 만든_게시판을_alias_로_찾는다() {
    var board = newBoard(boardService);

    var found = boardService.findByAlias(board.getAlias());

    assertThat(found.getId()).isEqualTo(board.getId());
    assertThat(found.getJsonConfig()).containsEntry("key1", "value1");
  }

  @Test
  void 게시판_설정을_고친다() {
    var board = newBoard(boardService);
    var jsonConfig = new HashMap<String, Object>(board.getJsonConfig());
    jsonConfig.put("key2", "value2");
    board.setJsonConfig(jsonConfig);

    boardService.update(board);

    assertThat(boardService.findByAlias(board.getAlias()).getJsonConfig())
        .containsEntry("key2", "value2");
  }
}
