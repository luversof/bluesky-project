package net.luversof.core.env;

import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.ClassUtils;

/**
 * springdoc 을 쓰는 앱은 eureka metadata 에 api 문서 경로(api-docs)를 싣는다. bluesky-web-apidocs 가 이 값으로 문서 목록을
 * 만든다.
 *
 * <p>가장 낮은 우선순위로 넣으므로 앱이 {@code eureka.instance.metadata-map.api-docs} 를 직접 주면 그 값이 이긴다.
 */
public class ApiDocsMetadataEnvironmentPostProcessor implements EnvironmentPostProcessor {

  static final String SPRINGDOC_CLASS = "org.springdoc.core.configuration.SpringDocConfiguration";

  static final String PROPERTY = "eureka.instance.metadata-map.api-docs";

  @Override
  public void postProcessEnvironment(
      ConfigurableEnvironment environment, SpringApplication application) {
    if (!ClassUtils.isPresent(SPRINGDOC_CLASS, application.getClassLoader())) {
      return;
    }
    environment
        .getPropertySources()
        .addLast(
            new MapPropertySource(
                "apiDocsMetadata", Map.of(PROPERTY, "${springdoc.api-docs.path:/v3/api-docs}")));
  }
}
