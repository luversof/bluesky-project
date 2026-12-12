package net.luversof.web.gate.board.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.htmx.annotation.HtmxResponseHeader;
import net.luversof.web.gate.board.httpexchange.BoardArticleClient;
import net.luversof.web.gate.board.service.BoardUserInfoService;

@Controller
@RequestMapping(value = "/board/htmx", produces = MediaType.TEXT_HTML_VALUE)
@HtmxResponseHeader("#{boardMode}HtmxResponseTrigger")
public class BoardHtmxController {

  private BoardArticleClient boardArticleClient;

  private BoardUserInfoService boardUserInfoService;

  @Autowired
  public void setBoardArticleClient(BoardArticleClient boardArticleClient) {
    this.boardArticleClient = boardArticleClient;
  }

  @Autowired
  public void setBoardUserInfoService(BoardUserInfoService boardUserInfoService) {
    this.boardUserInfoService = boardUserInfoService;
  }

  @GetMapping("/{boardAlias}/{boardMode:list}")
  public String boardArticlePage(
      @PathVariable String boardAlias,
      @PathVariable String boardMode,
      @RequestParam(defaultValue = "1") int page,
      Model model) {
    // 쪽 번호는 화면과 같은 1부터(공용 htmxPagination · data-page-param-from-query). api 는 0부터라 하나 뺀다.
    Pageable pageable =
        PageRequest.of(Math.max(page - 1, 0), 20, Sort.by(Direction.DESC, "createdDate"));
    var pageResponse =
        boardUserInfoService.enrich(boardArticleClient.findByBoardAlias(boardAlias, pageable));
    model.addAttribute("page", pageResponse.toPage());
    model.addAttribute("boardAlias", boardAlias);
    return "board/htmx/list";
  }
}
