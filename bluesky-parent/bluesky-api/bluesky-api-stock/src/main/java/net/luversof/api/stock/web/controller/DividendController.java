package net.luversof.api.stock.web.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import net.luversof.api.stock.repository.DividendRepository;
import net.luversof.api.stock.service.DividendService;
import net.luversof.api.stock.web.dto.request.DividendSearchRequest;
import net.luversof.api.stock.web.dto.response.DividendMetaResponse;
import net.luversof.api.stock.web.dto.response.DividendResponse;

/** 배당 */
@RestController
@RequestMapping("/api/dividend")
public class DividendController {

  @Autowired private DividendService dividendService;

  /**
   * 배당 내역 검색
   *
   * @param request 사용자 · 기간 · 계좌 · 종목 조건
   * @return 배당 내역
   */
  @GetMapping
  public List<DividendResponse> findDividends(DividendSearchRequest request) {
    // Map domain Dividend to API response DTO DividendResponse
    return dividendService.findDividends(request).stream()
        .map(d ->
            new DividendResponse(
                d.getId(),
                d.getAccountId(),
                d.getStockItemId(),
                d.getStockItemName(),
                d.getType(),
                d.getQuantity(),
                d.getAmountPerShare(),
                d.getTaxPerShare(),
                d.getGrossAmount(),
                d.getFee(),
                d.getTax(),
                d.getTaxableAmount(),
                d.getNetAmount(),
                d.getRecordDate(),
                d.getPayDate()))
        .toList();
  }

  /**
   * 세후 배당 합계 조회
   *
   * <p>같은 조건(계좌 · 종목 · 기간)의 합계. 합계 하나 때문에 목록 전체를 내려받지 않는다.
   */
  @GetMapping("/total")
  public BigDecimal findDividendTotal(DividendSearchRequest request) {
    return dividendService.sumNetAmount(request);
  }

  /**
   * 종목별 세후 배당 합계 조회
   *
   * <p>요약 화면이 종목마다 손익 부호를 셀 때 배당을 함께 얹으려면 종목별 배당이 필요하다. 목록 전체(실측 79,919 바이트)를 다시 받지 않는다.
   */
  @GetMapping("/totalByStockItem")
  public Map<UUID, BigDecimal> findDividendTotalByStockItem(DividendSearchRequest request) {
    return dividendService.sumNetAmountByStockItem(request);
  }

  /** 계좌별 세후 배당 합계(자산 현황 계좌 표의 총손익). */
  @GetMapping("/totalByAccount")
  public Map<UUID, BigDecimal> findDividendTotalByAccount(DividendSearchRequest request) {
    return dividendService.sumNetAmountByAccount(request);
  }

  /**
   * 배당 메타 조회
   *
   * <p>최초 기준일과 배당 보유 종목 ID. 필터 UI 용으로 전 기간 이력을 내려받던 것을 대체하는 경량 조회.
   */
  @GetMapping("/meta")
  public DividendMetaResponse findDividendMeta(
      @org.springframework.web.bind.annotation.RequestParam UUID userId) {
    return new DividendMetaResponse(
        dividendRepository.findFirstDividendBasisDateByUserId(userId),
        dividendRepository.findDistinctStockItemIdsByUserId(userId));
  }

  @org.springframework.beans.factory.annotation.Autowired
  private DividendRepository dividendRepository;
}
