package net.luversof.web.apidocs.config;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springdoc.core.properties.AbstractSwaggerUiConfigProperties.SwaggerUrl;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.webmvc.scalar.ScalarWebMvcController;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.discovery.composite.CompositeDiscoveryClient;
import org.springframework.cloud.client.discovery.event.HeartbeatEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.scalar.maven.core.config.ScalarSource;
import com.scalar.maven.webmvc.SpringBootScalarProperties;

/**
 * eureka 에 api-docs metadata 를 실은 서비스로 Swagger UI · Scalar 문서 목록을 채운다.
 *
 * <p>metadata 는 bluesky-core 가 springdoc 을 쓰는 앱에 자동으로 싣는다. eureka 목록이 갱신될 때(HeartbeatEvent, 기본
 * 30초)마다 다시 만들므로 서비스를 더하거나 내려도 여기서 고칠 것이 없다. 두 UI 모두 요청마다 이 속성을 복사해 쓴다.
 *
 * <p>shortcut: 외부 주소는 이름 규칙으로 만든다(게이트웨이 Host 와 이름이 어긋나는 서비스가 생기면 metadata 에 주소를 싣는 방식으로).
 */
@Component
public class ApiDocsSources {

  static final String METADATA_KEY = "api-docs";

  /** bluesky-{type}-{name} → https://{name}.{type}.bluesky.local (게이트웨이 Host 규칙). */
  private static final Pattern SERVICE_NAME = Pattern.compile("^bluesky-([a-z]+)-(.+)$");

  private final DiscoveryClient discoveryClient;
  private final SwaggerUiConfigProperties swaggerUi;
  private final SpringBootScalarProperties scalar;

  public ApiDocsSources(
      DiscoveryClient discoveryClient,
      SwaggerUiConfigProperties swaggerUi,
      SpringBootScalarProperties scalar) {
    this.discoveryClient = discoveryClient;
    this.swaggerUi = swaggerUi;
    this.scalar = scalar;
  }

  @EventListener({ApplicationReadyEvent.class, HeartbeatEvent.class})
  public void refresh() {
    List<Doc> docs = docs(discoveryClient);

    Set<SwaggerUrl> urls = new LinkedHashSet<>();
    List<ScalarSource> sources =
        docs.stream()
            .map(doc -> {
              SwaggerUrl url = new SwaggerUrl();
              url.setName(doc.name());
              url.setUrl(doc.url());
              urls.add(url);

              ScalarSource source = new ScalarSource();
              source.setTitle(doc.name());
              source.setUrl(doc.url());
              return source;
            })
            .toList();

    swaggerUi.setUrls(urls);
    scalar.setSources(sources);
  }

  /**
   * Scalar 화면 컨트롤러를 이 객체가 채우는 {@code scalar} 인스턴스로 만든다.
   *
   * <p>scalar 0.8 의 SpringBootScalarProperties 는 prototype bean 이라, springdoc 이 만드는 컨트롤러는 다른 인스턴스를
   * 받아 위에서 채운 목록을 보지 못한다. springdoc 쪽 컨트롤러는 {@code @ConditionalOnMissingBean} 이라 이 bean 이 있으면 만들어지지
   * 않는다.
   */
  @Bean
  ScalarWebMvcController apiDocsScalarController(
      SpringDocConfigProperties springDocConfigProperties) {
    return new ScalarWebMvcController(scalar, springDocConfigProperties);
  }

  /**
   * UP 인 서비스 중 api-docs metadata 가 있는 것, 이름순.
   *
   * <p>composite 는 서비스마다 처음 찾은 client 의 인스턴스만 돌려준다. k8s 에서는 kubernetes client 가 같은 이름으로 metadata 없는
   * 인스턴스를 먼저 내놓으므로 client 를 하나씩 본다.
   */
  static List<Doc> docs(DiscoveryClient discoveryClient) {
    List<DiscoveryClient> clients =
        discoveryClient instanceof CompositeDiscoveryClient composite
            ? composite.getDiscoveryClients()
            : List.of(discoveryClient);
    Map<String, Doc> docs = new TreeMap<>();
    for (DiscoveryClient client : clients) {
      for (String serviceId : client.getServices()) {
        client.getInstances(serviceId).stream()
            .map(instance ->
                Doc.of(instance.getServiceId(), instance.getMetadata().get(METADATA_KEY)))
            .flatMap(Optional::stream)
            .findFirst()
            .ifPresent(doc -> docs.putIfAbsent(doc.name(), doc));
      }
    }
    return List.copyOf(docs.values());
  }

  record Doc(String name, String url) {

    /** k8sdev eureka 이름(bluesky-api-board-service)을 외부 주소로 바꾼다. 규칙에 맞지 않거나 경로가 없으면 빈 값. */
    static Optional<Doc> of(String serviceId, String path) {
      if (!StringUtils.hasText(path)) {
        return Optional.empty();
      }
      String name = serviceId.toLowerCase(Locale.ROOT).replaceFirst("-service$", "");
      Matcher matcher = SERVICE_NAME.matcher(name);
      if (!matcher.matches()) {
        return Optional.empty();
      }
      String host = matcher.group(2) + "." + matcher.group(1) + ".bluesky.local";
      return Optional.of(new Doc(name, "https://" + host + path));
    }
  }
}
