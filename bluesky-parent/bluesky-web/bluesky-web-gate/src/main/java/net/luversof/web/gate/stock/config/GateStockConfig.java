package net.luversof.web.gate.stock.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import net.luversof.web.gate.stock.httpexchange.AccountClient;
import net.luversof.web.gate.stock.httpexchange.ActivityFilterIdsClient;
import net.luversof.web.gate.stock.httpexchange.DataFirstDateClient;
import net.luversof.web.gate.stock.httpexchange.DataStatusClient;
import net.luversof.web.gate.stock.httpexchange.DividendClient;
import net.luversof.web.gate.stock.httpexchange.DividendTaxReportClient;
import net.luversof.web.gate.stock.httpexchange.HighDividendDesignationClient;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient;
import net.luversof.web.gate.stock.httpexchange.LedgerIntegrityClient;
import net.luversof.web.gate.stock.httpexchange.MonthlyDividendCatalogClient;
import net.luversof.web.gate.stock.httpexchange.MonthlyDividendPayoutClient;
import net.luversof.web.gate.stock.httpexchange.MonthlyDividendProfileClient;
import net.luversof.web.gate.stock.httpexchange.MonthlyDividendSnapshotClient;
import net.luversof.web.gate.stock.httpexchange.PeriodSummaryClient;
import net.luversof.web.gate.stock.httpexchange.RetirementPlanClient;
import net.luversof.web.gate.stock.httpexchange.StockAdminClient;
import net.luversof.web.gate.stock.httpexchange.StockAnalysisClient;
import net.luversof.web.gate.stock.httpexchange.StockItemClient;
import net.luversof.web.gate.stock.httpexchange.TradeClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;
import net.luversof.web.gate.stock.httpexchange.YearlyCostClient;

@Configuration
public class GateStockConfig {

  /**
   * 한 화면을 그리는 데 필요한 서로 독립적인 api-stock 호출을 동시에 던지기 위한 실행기.
   *
   * <p>RestClient 인터셉터가 SecurityContextHolder(ThreadLocal) 에서 토큰을 꺼내므로 반드시
   * DelegatingSecurityContextExecutorService 로 감싸야 한다. 감싸지 않으면 호출은 성공하지만 Authorization 헤더가 조용히 빠진다.
   *
   * <p>작업이 전부 I/O 대기라 가상 스레드를 쓴다(요청당 몇 개, 풀 크기 제한 불필요).
   */
  @Bean(destroyMethod = "shutdown")
  ExecutorService stockRemoteCallExecutor() {
    // 로케일도 같이 실어 보낸다 - 없으면 비동기로 만든 메시지가 기본 로케일로 풀린다
    // (실측 2026-09-11: 영어 화면의 매매 이력 제목이 "Trade History 전체").
    return new LocaleContextExecutorService(
        new DelegatingSecurityContextExecutorService(Executors.newVirtualThreadPerTaskExecutor()));
  }

  @Bean
  HttpServiceProxyFactory stockHttpServiceProxyFactory(
      Function<String, HttpServiceProxyFactory> httpServiceProxyFactoryBuilder,
      @Value("${spring.http.serviceclient.client-stock.base-url:}") String baseUrl) {
    return httpServiceProxyFactoryBuilder.apply(baseUrl);
  }

  @Bean
  PeriodSummaryClient periodSummaryClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(PeriodSummaryClient.class);
  }

  @Bean
  YearlyCostClient yearlyCostClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(YearlyCostClient.class);
  }

  @Bean
  AccountClient accountClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(AccountClient.class);
  }

  @Bean
  DataStatusClient dataStatusClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(DataStatusClient.class);
  }

  @Bean
  StockAnalysisClient stockAnalysisClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(StockAnalysisClient.class);
  }

  @Bean
  LedgerIntegrityClient ledgerIntegrityClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(LedgerIntegrityClient.class);
  }

  @Bean
  ActivityFilterIdsClient activityFilterIdsClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(ActivityFilterIdsClient.class);
  }

  @Bean
  DataFirstDateClient dataFirstDateClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(DataFirstDateClient.class);
  }

  @Bean
  DividendClient dividendClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(DividendClient.class);
  }

  @Bean
  StockAdminClient stockAdminClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(StockAdminClient.class);
  }

  @Bean
  StockItemClient stockItemClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(StockItemClient.class);
  }

  @Bean
  MonthlyDividendSnapshotClient monthlyDividendSnapshotClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(MonthlyDividendSnapshotClient.class);
  }

  /** 월배당 ETF 목록(종목 단위). 사용자 요청 2026-09-21 로 들어온 화면이 쓴다. */
  @Bean
  MonthlyDividendCatalogClient monthlyDividendCatalogClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(MonthlyDividendCatalogClient.class);
  }

  @Bean
  DividendTaxReportClient dividendTaxReportClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(DividendTaxReportClient.class);
  }

  @Bean
  IndexComparisonClient indexComparisonClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(IndexComparisonClient.class);
  }

  @Bean
  RetirementPlanClient retirementPlanClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(RetirementPlanClient.class);
  }

  @Bean
  HighDividendDesignationClient highDividendDesignationClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(HighDividendDesignationClient.class);
  }

  @Bean
  MonthlyDividendProfileClient monthlyDividendProfileClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(MonthlyDividendProfileClient.class);
  }

  @Bean
  MonthlyDividendPayoutClient monthlyDividendPayoutClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(MonthlyDividendPayoutClient.class);
  }

  @Bean
  TradeClient tradeClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(TradeClient.class);
  }

  @Bean
  TradeProfitClient tradeProfitClient(
      @Qualifier("stockHttpServiceProxyFactory")
          HttpServiceProxyFactory stockHttpServiceProxyFactory) {
    return stockHttpServiceProxyFactory.createClient(TradeProfitClient.class);
  }
}
