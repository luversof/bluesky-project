package net.luversof.api.blog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.luversof.boot.exception.BlueskyException;
import net.luversof.api.blog.domain.mariadb.BlogArticle;
import net.luversof.api.blog.domain.mariadb.BlogArticleCategory;
import net.luversof.api.blog.repository.mariadb.BlogArticleCategoryRepository;
import net.luversof.api.blog.repository.mariadb.BlogArticleRepository;

/** 글을 고칠 때 바꾼 카테고리가 저장된다 - 예전엔 요청 객체에만 넣고 저장 대상에는 옮기지 않았다(2026-12-01 감사). */
class BlogArticleServiceCategoryTest {

  private final BlogArticleRepository articles = mock(BlogArticleRepository.class);
  private final BlogArticleCategoryRepository categories =
      mock(BlogArticleCategoryRepository.class);
  private final BlogArticleService service = new BlogArticleService();
  private final BlogArticle stored = new BlogArticle();

  BlogArticleServiceCategoryTest() {
    ReflectionTestUtils.setField(service, "blogArticleRepository", articles);
    ReflectionTestUtils.setField(service, "blogArticleCategoryRepository", categories);
    stored.setBlogArticleId("a1");
    stored.setBlogId("b1");
    stored.setUserId("owner");
    stored.setBlogArticleCategory(category(1, "c-old", "b1"));
    when(articles.findByBlogArticleId("a1")).thenReturn(Optional.of(stored));
    when(articles.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(categories.findByBlogArticleCategoryId("c-new"))
        .thenReturn(Optional.of(category(2, "c-new", "b1")));
    when(categories.findByBlogArticleCategoryId("c-other"))
        .thenReturn(Optional.of(category(3, "c-other", "b2")));
  }

  private static BlogArticleCategory category(long idx, String id, String blogId) {
    var category = new BlogArticleCategory();
    category.setIdx(idx);
    category.setBlogArticleCategoryId(id);
    category.setBlogId(blogId);
    return category;
  }

  /** 화면은 blogId 없이 보낸다 - 저장된 글의 블로그로 확인한다 */
  private static BlogArticle request(BlogArticleCategory category) {
    var request = new BlogArticle();
    request.setBlogArticleId("a1");
    request.setUserId("owner");
    request.setTitle("t");
    request.setContent("c");
    request.setBlogArticleCategory(category);
    return request;
  }

  @Test
  void changedCategoryIsSaved() {
    var saved = service.update(request(category(2, "c-new", null)));

    assertThat(saved.getBlogArticleCategory().getBlogArticleCategoryId()).isEqualTo("c-new");
  }

  @Test
  void categoryOmittedKeepsTheCurrentOne() {
    var saved = service.update(request(null));

    assertThat(saved.getBlogArticleCategory().getBlogArticleCategoryId()).isEqualTo("c-old");
  }

  @Test
  void categoryOfAnotherBlogIsRejected() {
    assertThatThrownBy(() -> service.update(request(category(3, "c-other", null))))
        .isInstanceOf(BlueskyException.class);
  }
}
