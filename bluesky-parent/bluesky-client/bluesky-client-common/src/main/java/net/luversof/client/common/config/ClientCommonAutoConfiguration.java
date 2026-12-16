package net.luversof.client.common.config;

import java.time.Duration;
import java.util.function.Function;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientBuilderConfigurer;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Scope;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import io.github.luversof.boot.web.client.BlueskyClientResponseErrorHandler;
import io.github.luversof.boot.web.service.invoker.PageableHttpServiceArgumentResolver;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration(before = RestClientAutoConfiguration.class)
public class ClientCommonAutoConfiguration {

  /** 클러스터 안 연결은 수 ms 다. 배포로 사라진 pod 주소는 거부 응답도 없어, 짧게 끊어야 다른 pod 로 빨리 재시도한다. */
  private static final Duration POD_CONNECT_TIMEOUT = Duration.ofSeconds(1);

  @Bean
  @ConditionalOnMissingBean
  RestClient restClient(@Qualifier("restClientBuilder") RestClient.Builder builder) {
    return builder.build();
  }

  /**
   * 이름 없이 {@link RestClient.Builder} 를 받는 쪽(Eureka 클라이언트 등)이 쓴다. 우리 API 오류 처리기를 붙이지 않는다: Eureka 는
   * heartbeat 의 404 를 보고 다시 등록하는데, 처리기가 먼저 예외로 바꾸면 Eureka 서버가 재시작한 뒤 다시 등록하지 못한다.
   */
  @Bean
  @Scope("prototype")
  @Primary
  RestClient.Builder defaultRestClientBuilder(
      RestClientBuilderConfigurer restClientBuilderConfigurer) {
    return restClientBuilderConfigurer.configure(RestClient.builder());
  }

  @Bean
  @Scope("prototype")
  RestClient.Builder restClientBuilder(
      RestClientBuilderConfigurer restClientBuilderConfigurer, JsonMapper jsonMapper) {
    return apiBuilder(restClientBuilderConfigurer, jsonMapper);
  }

  @Bean
  @Scope("prototype")
  @LoadBalanced
  RestClient.Builder blueskyRestClientBuilder(
      RestClientBuilderConfigurer restClientBuilderConfigurer,
      JsonMapper jsonMapper,
      ClientHttpRequestFactoryBuilder<?> requestFactoryBuilder,
      HttpClientSettings httpClientSettings) {
    return apiBuilder(restClientBuilderConfigurer, jsonMapper)
        .requestFactory(
            requestFactoryBuilder.build(
                httpClientSettings.withConnectTimeout(POD_CONNECT_TIMEOUT)));
  }

  private static RestClient.Builder apiBuilder(
      RestClientBuilderConfigurer restClientBuilderConfigurer, JsonMapper jsonMapper) {
    return restClientBuilderConfigurer
        .configure(RestClient.builder())
        .defaultStatusHandler(
            HttpStatusCode::isError, new BlueskyClientResponseErrorHandler(jsonMapper));
  }

  @Bean
  @ConditionalOnMissingBean
  PageableHttpServiceArgumentResolver pageableHttpServiceArgumentResolver() {
    return new PageableHttpServiceArgumentResolver();
  }

  @Bean
  @ConditionalOnMissingBean
  Function<String, HttpServiceProxyFactory> httpServiceProxyFactoryBuilder(
      @LoadBalanced ObjectProvider<RestClient.Builder> loadBalancedRestClientBuilderProvider,
      @Qualifier("restClientBuilder") ObjectProvider<RestClient.Builder> restClientBuilderProvider,
      PageableHttpServiceArgumentResolver pageableHttpServiceArgumentResolver) {
    return baseUrl -> {
      RestClient.Builder builder;
      if (baseUrl.startsWith("lb://")) {
        builder = loadBalancedRestClientBuilderProvider.getObject();
      } else {
        builder = restClientBuilderProvider.getObject();
      }

      RestClient restClient = builder.baseUrl(baseUrl).build();
      return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
          .customArgumentResolver(pageableHttpServiceArgumentResolver)
          .build();
    };
  }

  @Bean
  HttpServiceProxyFactory clientCommonHttpServiceProxyFactory(
      RestClient restClient,
      PageableHttpServiceArgumentResolver pageableHttpServiceArgumentResolver) {
    return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
        .customArgumentResolver(pageableHttpServiceArgumentResolver)
        .build();
  }
}
