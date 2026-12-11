package net.luversof.web.gate.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.netflix.eureka.http.RestClientTransportClientFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.netflix.appinfo.InstanceInfo;
import com.netflix.discovery.shared.resolver.DefaultEndpoint;
import com.sun.net.httpserver.HttpServer;

import net.luversof.client.common.config.ClientCommonAutoConfiguration;

/**
 * Eureka 서버가 재시작하면 heartbeat 에 본문 없는 404 를 준다. Eureka 클라이언트는 그 404 를 보고 다시 등록하므로, 우리 API 오류 처리기가 먼저
 * 예외로 바꾸면 안 된다(재시작할 때까지 등록이 사라졌다).
 */
class EurekaReRegisterTest {

  @Test
  void heartbeat404ReachesTheEurekaClientButApiCallsStillFail() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          exchange.sendResponseHeaders(404, -1);
          exchange.close();
        });
    server.start();
    var url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    try {
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  ClientCommonAutoConfiguration.class,
                  RestClientAutoConfiguration.class,
                  JacksonAutoConfiguration.class))
          .run(context -> {
            // Eureka 는 이름 없이 RestClient.Builder 를 받는다
            var eureka =
                new RestClientTransportClientFactory(
                        Optional.empty(),
                        Optional.empty(),
                        (ssl, verifier) -> new HttpComponentsClientHttpRequestFactory(),
                        () -> context.getBean(RestClient.Builder.class))
                    .newClient(new DefaultEndpoint(url));
            var instance =
                InstanceInfo.Builder.newBuilder().setAppName("APP").setInstanceId("id").build();
            assertThat(eureka.sendHeartBeat("APP", "id", instance, null).getStatusCode())
                .isEqualTo(404);

            for (var api :
                new RestClient[] {
                  context.getBean(RestClient.class),
                  context.getBean("restClientBuilder", RestClient.Builder.class).build()
                }) {
              assertThatThrownBy(() -> api.get().uri(url).retrieve().toBodilessEntity())
                  .isExactlyInstanceOf(RestClientResponseException.class);
            }
          });
    } finally {
      server.stop(0);
    }
  }
}
