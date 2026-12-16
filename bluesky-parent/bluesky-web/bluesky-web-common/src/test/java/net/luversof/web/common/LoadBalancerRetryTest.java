package net.luversof.web.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.client.CommonsClientAutoConfiguration;
import org.springframework.cloud.client.discovery.composite.CompositeDiscoveryClientAutoConfiguration;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryClientAutoConfiguration;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.cloud.commons.util.UtilAutoConfiguration;
import org.springframework.cloud.loadbalancer.config.BlockingLoadBalancerClientAutoConfiguration;
import org.springframework.cloud.loadbalancer.config.LoadBalancerAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;

/** 배포로 내려간 pod 주소가 목록에 남아 있어도 호출이 실패하지 않는지, 실제 bootstrap.yml 값으로 본다. */
class LoadBalancerRetryTest {

  private static final String PREFIX = "spring.cloud.loadbalancer.";

  private final AtomicInteger received = new AtomicInteger();

  private HttpServer alive;

  private int deadPort;

  @BeforeEach
  void startServer() throws IOException {
    var loopback = InetAddress.getByName("127.0.0.1");
    alive = HttpServer.create(new InetSocketAddress(loopback, 0), 0);
    alive.createContext(
        "/ok",
        exchange -> {
          received.incrementAndGet();
          exchange.sendResponseHeaders(204, -1);
          exchange.close();
        });
    // 요청을 받은 뒤 응답 없이 끊는다
    alive.createContext(
        "/broken",
        exchange -> {
          received.incrementAndGet();
          exchange.close();
        });
    alive.start();
    try (var socket = new ServerSocket(0, 1, loopback)) {
      deadPort = socket.getLocalPort();
    }
  }

  @AfterEach
  void stopServer() {
    alive.stop(0);
  }

  @Test
  void connectionFailureMovesToAnotherInstance() throws IOException {
    runner(deadPort, alive.getAddress().getPort())
        .run(context -> {
          var client = client(context.getBean(RestClient.Builder.class));
          for (int i = 0; i < 4; i++) {
            client.get().uri("/ok").retrieve().toBodilessEntity();
            client.post().uri("/ok").body("x").retrieve().toBodilessEntity();
          }
          assertThat(received).hasValue(8);
        });
  }

  /** 서버가 이미 받은 저장 요청은 다시 보내지 않는다. */
  @Test
  void receivedPostIsNotSentAgain() throws IOException {
    int port = alive.getAddress().getPort();
    runner(port, port)
        .run(context -> {
          var client = client(context.getBean(RestClient.Builder.class));
          assertThatThrownBy(
                  () -> client.post().uri("/broken").body("x").retrieve().toBodilessEntity())
              .isInstanceOf(ResourceAccessException.class);
          assertThat(received).hasValue(1);
        });
  }

  private static RestClient client(RestClient.Builder builder) {
    return builder.baseUrl("http://svc").build();
  }

  private static ApplicationContextRunner runner(int... ports) throws IOException {
    var runner =
        new ApplicationContextRunner()
            .withConfiguration(
                AutoConfigurations.of(
                    CommonsClientAutoConfiguration.class,
                    UtilAutoConfiguration.class,
                    SimpleDiscoveryClientAutoConfiguration.class,
                    CompositeDiscoveryClientAutoConfiguration.class,
                    LoadBalancerAutoConfiguration.class,
                    BlockingLoadBalancerClientAutoConfiguration.class,
                    org.springframework.cloud.client.loadbalancer.LoadBalancerAutoConfiguration
                        .class))
            .withUserConfiguration(ClientConfiguration.class);
    for (int i = 0; i < ports.length; i++) {
      runner =
          runner.withPropertyValues(
              "spring.cloud.discovery.client.simple.instances.svc[%d].uri=http://127.0.0.1:%d"
                  .formatted(i, ports[i]));
    }
    for (var source :
        new YamlPropertySourceLoader().load("bootstrap", new ClassPathResource("bootstrap.yml"))) {
      for (var name : ((EnumerablePropertySource<?>) source).getPropertyNames()) {
        if (name.startsWith(PREFIX)) {
          runner = runner.withPropertyValues(name + "=" + source.getProperty(name));
        }
      }
    }
    return runner;
  }

  @Configuration
  static class ClientConfiguration {

    @Bean
    @LoadBalanced
    RestClient.Builder restClientBuilder() {
      return RestClient.builder();
    }
  }
}
