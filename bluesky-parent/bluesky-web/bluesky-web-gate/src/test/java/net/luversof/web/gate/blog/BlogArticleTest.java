package net.luversof.web.gate.blog;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.luversof.boot.exception.BlueskyException;
import net.luversof.GeneralWebTest;
import net.luversof.web.gate.blog.domain.BlogArticle;
import net.luversof.web.gate.blog.httpexchange.BlogArticleClient;

class BlogArticleTest implements GeneralWebTest {

  @Autowired private BlogArticleClient blogArticleClient;

  /** 없는 글을 지우면 api-blog 의 오류가 그대로 온다. */
  @Test
  void deleteMissingArticleFails() {
    var blogArticle = BlogArticle.builder().blogArticleId("TEST").userId("user").build();

    assertThatThrownBy(() -> blogArticleClient.delete(blogArticle))
        .isInstanceOf(BlueskyException.class)
        .asString()
        .contains("NOT_EXIST_BLOGARTICLE");
  }
}
