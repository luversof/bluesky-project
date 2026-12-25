package net.luversof.api.stock.web.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import net.luversof.api.stock.service.IndexComparisonService;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse;

/**
 * 지수 비교
 *
 * <p>보유 월배당 ETF(커버드콜 · 리츠)를 KOSPI200 총수익과 견준다.
 */
@RestController
@RequestMapping("/api/indexComparison")
public class IndexComparisonController {

  @Autowired private IndexComparisonService indexComparisonService;

  /**
   * 보유 ETF 와 KOSPI200 비교
   *
   * @param userId 사용자
   * @param dividends false 면 종목과 지수 모두 배당을 빼고 시세만 견준다
   * @return 연도별 · 기간별 총수익과 같은 돈으로 지수를 샀을 때의 결과. 지수 시세가 없으면 asOf 가 null
   */
  @GetMapping
  public IndexComparisonResponse compare(
      @RequestParam UUID userId, @RequestParam(defaultValue = "true") boolean dividends) {
    return indexComparisonService.compare(userId, dividends);
  }

  /** 코스피200 총수익 지수(날짜 -> 배수). 2016-12-01 부터이며 시세가 없으면 비어 있다. 아무 기간의 수익률이나 두 날의 비로 낸다. */
  @GetMapping("/index")
  public Map<LocalDate, Double> index() {
    return indexComparisonService.index();
  }

  /**
   * 월배당 목록 밖의 보유 종목과, 견줄 개별 주식
   *
   * @param userId 사용자
   * @param dividends false 면 배당을 뺀 지수와 견준다
   * @return money 가 있으면 보유 종목이다. 지수 시세가 없으면 빈 목록
   */
  @GetMapping("/stocks")
  public List<IndexComparisonResponse.Item> stocks(
      @RequestParam UUID userId, @RequestParam(defaultValue = "true") boolean dividends) {
    return indexComparisonService.stocks(userId, dividends);
  }
}
