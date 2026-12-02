package net.luversof.web.apidocs.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.discovery.composite.CompositeDiscoveryClient;

import net.luversof.web.apidocs.config.ApiDocsSources.Doc;

class ApiDocsSourcesTest {

  @Test
  void serviceIdBecomesExternalHost() {
    assertThat(Doc.of("BLUESKY-API-BOARD-SERVICE", "/v3/api-docs"))
        .contains(new Doc("bluesky-api-board", "https://board.api.bluesky.local/v3/api-docs"));
    assertThat(Doc.of("bluesky-web-dynamiccrud2-service", "/v3/api-docs"))
        .contains(
            new Doc(
                "bluesky-web-dynamiccrud2", "https://dynamiccrud2.web.bluesky.local/v3/api-docs"));
  }

  @Test
  void skipsServicesWithoutDocsOrOutsideNamingRule() {
    assertThat(Doc.of("bluesky-web-user-service", null)).isEmpty();
    assertThat(Doc.of("bluesky-web-apidocs-service", "")).isEmpty();
    assertThat(Doc.of("other-service", "/v3/api-docs")).isEmpty();
  }

  @Test
  void docsAreSortedAndOnlyFromServicesWithMetadata() {
    DiscoveryClient eureka =
        client(
            Map.of(
                "bluesky-web-gate-service", List.of(instance("bluesky-web-gate-service", true)),
                "bluesky-api-user-service", List.of(instance("bluesky-api-user-service", true)),
                "bluesky-web-user-service", List.of(instance("bluesky-web-user-service", false)),
                "bluesky-api-blog-service", List.of()));

    assertThat(ApiDocsSources.docs(eureka))
        .extracting(Doc::name)
        .containsExactly("bluesky-api-user", "bluesky-web-gate");
  }

  @Test
  void findsMetadataEvenWhenAnotherClientAnswersFirst() {
    // k8s: kubernetes client 가 같은 서비스 이름으로 metadata 없는 인스턴스를 먼저 내놓는다.
    DiscoveryClient kubernetes =
        client(
            Map.of(
                "bluesky-api-user-service", List.of(instance("bluesky-api-user-service", false))));
    DiscoveryClient eureka =
        client(
            Map.of(
                "bluesky-api-user-service", List.of(instance("bluesky-api-user-service", true))));

    // CompositeDiscoveryClient 는 받은 목록을 정렬하므로 바꿀 수 있는 목록으로 넘긴다.
    var clients = new ArrayList<>(List.of(kubernetes, eureka));
    assertThat(ApiDocsSources.docs(new CompositeDiscoveryClient(clients)))
        .extracting(Doc::name)
        .containsExactly("bluesky-api-user");
  }

  private static DiscoveryClient client(Map<String, List<ServiceInstance>> instances) {
    return new DiscoveryClient() {
      @Override
      public String description() {
        return "test";
      }

      @Override
      public List<ServiceInstance> getInstances(String serviceId) {
        return instances.getOrDefault(serviceId, List.of());
      }

      @Override
      public List<String> getServices() {
        return List.copyOf(instances.keySet());
      }
    };
  }

  private static ServiceInstance instance(String serviceId, boolean hasDocs) {
    return new DefaultServiceInstance(
        serviceId + "-1",
        serviceId,
        "10.0.0.1",
        8080,
        false,
        hasDocs ? Map.of(ApiDocsSources.METADATA_KEY, "/v3/api-docs") : Map.of());
  }
}
