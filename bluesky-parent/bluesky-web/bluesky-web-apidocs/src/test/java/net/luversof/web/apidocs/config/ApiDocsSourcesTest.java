package net.luversof.web.apidocs.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.netflix.appinfo.InstanceInfo;
import com.netflix.appinfo.InstanceInfo.InstanceStatus;
import com.netflix.discovery.shared.Application;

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
  void docsAreSortedAndOnlyFromUpInstancesWithMetadata() {
    List<Application> applications =
        List.of(
            application("BLUESKY-WEB-GATE-SERVICE", InstanceStatus.UP, true),
            application("BLUESKY-API-USER-SERVICE", InstanceStatus.UP, true),
            application("BLUESKY-WEB-USER-SERVICE", InstanceStatus.UP, false),
            application("BLUESKY-API-BOARD-SERVICE", InstanceStatus.DOWN, true));

    assertThat(ApiDocsSources.docs(applications))
        .extracting(Doc::name)
        .containsExactly("bluesky-api-user", "bluesky-web-gate");
  }

  private static Application application(String name, InstanceStatus status, boolean hasDocs) {
    InstanceInfo instance =
        InstanceInfo.Builder.newBuilder()
            .setAppName(name)
            .setHostName("10.0.0.1")
            .setStatus(status)
            .setMetadata(hasDocs ? Map.of(ApiDocsSources.METADATA_KEY, "/v3/api-docs") : Map.of())
            .build();
    return new Application(name, List.of(instance));
  }
}
