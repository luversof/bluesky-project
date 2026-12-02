package net.luversof.web.apidocs.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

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
    DiscoveryClient discoveryClient =
        new DiscoveryClient() {
          final Map<String, List<ServiceInstance>> instances =
              Map.of(
                  "bluesky-web-gate-service", List.of(instance("bluesky-web-gate-service", true)),
                  "bluesky-api-user-service", List.of(instance("bluesky-api-user-service", true)),
                  "bluesky-web-user-service", List.of(instance("bluesky-web-user-service", false)),
                  "bluesky-api-blog-service", List.of());

          @Override
          public String description() {
            return "test";
          }

          @Override
          public List<ServiceInstance> getInstances(String serviceId) {
            return instances.get(serviceId);
          }

          @Override
          public List<String> getServices() {
            return List.copyOf(instances.keySet());
          }
        };

    assertThat(ApiDocsSources.docs(discoveryClient))
        .extracting(Doc::name)
        .containsExactly("bluesky-api-user", "bluesky-web-gate");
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
