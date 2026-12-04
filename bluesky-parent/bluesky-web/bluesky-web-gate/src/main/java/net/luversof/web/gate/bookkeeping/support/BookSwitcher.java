package net.luversof.web.gate.bookkeeping.support;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary;

/**
 * 가계부 머리의 가계부 고르기가 쓰는 목록. 모든 가계부 화면의 껍데기(bookkeepingLayout)가 부르므로 화면마다 목록을 넘기지 않게 여기서 읽는다.
 *
 * <p>shortcut: 스프링이 만든 인스턴스의 클라이언트를 정적 필드로 쥔다(템플릿은 빈을 받지 못한다). 화면이 목록을 이미 가진 곳이 많아지면 컨트롤러가 넘기는 방식으로
 * 바꾼다.
 */
@Component
public class BookSwitcher {

  private static final Logger log = LoggerFactory.getLogger(BookSwitcher.class);

  private static BookClient client;

  BookSwitcher(BookClient bookClient) {
    setClient(bookClient);
  }

  private static void setClient(BookClient bookClient) {
    client = bookClient;
  }

  /** 로그인한 사용자의 가계부들. 못 불러오면 빈 목록(머리는 지금 가계부 이름만 보인다). */
  public static List<Book> mine() {
    if (client == null) {
      return List.of();
    }
    try {
      return client.list(UserUtil.requireUserId()).stream().map(BookSummary::book).toList();
    } catch (RuntimeException e) {
      log.warn("bookkeeping book list unavailable", e);
      return List.of();
    }
  }
}
