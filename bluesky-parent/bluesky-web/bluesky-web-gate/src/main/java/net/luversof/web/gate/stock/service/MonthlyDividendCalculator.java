package net.luversof.web.gate.stock.service;

import static net.luversof.web.gate.stock.util.StockAmountUtil.nz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import net.luversof.web.gate.stock.dto.response.MonthlyDividendPayoutResponse;
import net.luversof.web.gate.stock.dto.response.MonthlyDividendSnapshotResponse;
import net.luversof.web.gate.stock.dto.view.MonthlyDividendReferenceSummaryView;
import net.luversof.web.gate.stock.dto.view.MonthlyDividendSimulatorSummaryView;
import net.luversof.web.gate.stock.util.StockAmountUtil;
import net.luversof.web.gate.stock.util.StockFormatUtil;

/** 월배당 기준 데이터(payout)와 시뮬레이터 스냅샷에 대한 순수 집계 계산. 컨트롤러에서 분리해 단위 테스트가 가능하도록 한다. */
@Component
public class MonthlyDividendCalculator {

  /** 최근 12개월 지급 이력 기준 요약(최신/평균 주당 배당, 평균 과세표준 비율). */
  public MonthlyDividendReferenceSummaryView buildReferenceSummary(
      String symbol, List<MonthlyDividendPayoutResponse> payouts) {
    if (!StringUtils.hasText(symbol) || payouts == null || payouts.isEmpty()) {
      return new MonthlyDividendReferenceSummaryView(
          safeString(symbol),
          0,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          0,
          0,
          null,
          null);
    }

    List<MonthlyDividendPayoutResponse> lastYearRows = payouts.stream().limit(12).toList();
    BigDecimal latestDividendAmountPerShare =
        nz(lastYearRows.get(0).dividendAmountPerShare()).setScale(4, RoundingMode.HALF_UP);
    BigDecimal averageDividendAmountPerShare1y =
        lastYearRows.stream()
            .map(MonthlyDividendPayoutResponse::dividendAmountPerShare)
            .map(StockAmountUtil::nz)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .divide(BigDecimal.valueOf(lastYearRows.size()), 4, RoundingMode.HALF_UP);

    // 과세표준을 아는 행만 센다(api-stock MonthlyDividendPayoutService 와 같은 규칙, 2026-10-07).
    List<MonthlyDividendPayoutResponse> taxableKnownRows =
        lastYearRows.stream()
            .filter(row -> nz(row.dividendAmountPerShare()).signum() > 0)
            .filter(row -> row.taxableBasePerShare() != null)
            .toList();
    // 아는 행이 없으면 null(확인 안 됨) - 0 이면 "비과세" 로 읽힌다.
    BigDecimal averageTaxableBaseRatio1y =
        StockAmountUtil.percentOrNull(
            taxableKnownRows.stream()
                .map(MonthlyDividendPayoutResponse::taxableBasePerShare)
                .reduce(BigDecimal.ZERO, BigDecimal::add),
            taxableKnownRows.stream()
                .map(MonthlyDividendPayoutResponse::dividendAmountPerShare)
                .reduce(BigDecimal.ZERO, BigDecimal::add),
            2);

    MonthlyDividendPayoutResponse latestRow = lastYearRows.get(0);
    return new MonthlyDividendReferenceSummaryView(
        symbol.trim().toUpperCase(Locale.ROOT),
        payouts.size(),
        latestDividendAmountPerShare,
        averageDividendAmountPerShare1y,
        averageTaxableBaseRatio1y,
        // 화면 문구가 이 수를 말한다 - 둘은 서로 다를 수 있다(과세표준은 분배금이 0 보다 큰 행만 쓴다).
        lastYearRows.size(),
        taxableKnownRows.size(),
        latestRow.recordDate(),
        latestRow.payDate());
  }

  /**
   * 스냅샷 수량이 원장의 현재 보유와 얼마나 어긋났는지.
   *
   * @param staleCount 수량이 달라진 종목 수
   * @param totalAtCurrentQuantity 1주당 배당(스냅샷)은 그대로 두고 수량만 현재 값으로 바꿔 다시 낸 월배당 합계(평균 기준)
   * @param latestTotalAtCurrentQuantity 같은 방법의 최근 기준 합계(최근 1 회 주당 배당 x 현재 수량). 다가올 배당 카드가 최근을 앞에
   *     두면서(2026-10-13 사용자 선택) 안내도 최근 · 평균을 함께 적는다
   */
  public record CurrentQuantitySummary(
      long staleCount,
      BigDecimal totalAtCurrentQuantity,
      BigDecimal latestTotalAtCurrentQuantity) {}

  /**
   * 스냅샷의 보유 수량은 사람이 갱신한 시점의 값이라 원장과 어긋난다(실측 2026-08-23: 8 종목 중 7 종목, 예상 월배당이 1.66% 낮게 잡혔다).
   *
   * <p>1주당 배당은 스냅샷 그대로 두고 <b>수량만</b> 현재 값으로 바꿔 합계를 다시 낸다 &mdash; 스냅샷의 {@code
   * expectedMonthlyDividend} 가 정확히 {@code averageMonthlyDividendPerShare1y x heldQuantity} 임을 실측으로
   * 확인했다(8 건 전부 일치).
   *
   * <p>현재 수량을 알 수 없는 행(보유 목록에 없는 종목 등)은 스냅샷 값을 그대로 더하고 어긋난 것으로 세지 않는다.
   *
   * <p>같은 계산이 요약 화면 안에만 있었다. 월배당 시뮬레이터의 합계 카드도 같은 스냅샷 수량으로 계산되는데 안내가 없어, 행에는 "현재 N 주" 경고가 뜨는데 헤드라인
   * 합계만 조용히 옛 수량 기준이었다.
   */
  public static CurrentQuantitySummary currentQuantitySummary(
      List<MonthlyDividendSnapshotResponse> rows, Map<UUID, Integer> currentQuantityByStockItem) {
    long staleCount = 0;
    BigDecimal total = BigDecimal.ZERO;
    BigDecimal latestTotal = BigDecimal.ZERO;
    if (rows == null) {
      return new CurrentQuantitySummary(0, total, latestTotal);
    }
    Map<UUID, Integer> quantities =
        currentQuantityByStockItem != null ? currentQuantityByStockItem : Map.of();
    for (MonthlyDividendSnapshotResponse row : rows) {
      BigDecimal perShare = row.averageMonthlyDividendPerShare1y();
      Integer currentQuantity = quantities.get(row.stockItemId());
      // 최근 기준: 현재 수량을 알면 그 수량, 모르면 스냅샷 수량(평균 쪽과 같은 규칙).
      if (currentQuantity != null && row.latestMonthlyDividendPerShare() != null) {
        latestTotal =
            latestTotal.add(
                row.latestMonthlyDividendPerShare().multiply(BigDecimal.valueOf(currentQuantity)));
      } else {
        latestTotal = latestTotal.add(latestMonthlyDividend(row));
      }
      if (perShare == null || row.heldQuantity() == null || currentQuantity == null) {
        total = total.add(nz(row.expectedMonthlyDividend()));
        continue;
      }
      if (row.heldQuantity().intValue() != currentQuantity.intValue()) {
        staleCount++;
      }
      total = total.add(perShare.multiply(BigDecimal.valueOf(currentQuantity)));
    }
    return new CurrentQuantitySummary(staleCount, total, latestTotal);
  }

  /**
   * 1주당 배당은 스냅샷 그대로 두고 수량과 그 수량에서 나온 금액을 원장의 현재 보유로 바꾼 행들. 다가올 배당은 실제로 들어올 돈을 말하므로 저장해 둔 수량이 아니라 지금
   * 수량으로 센다(2026-12-24: 저장 뒤 더 산 종목이 있어 예상이 실제보다 15% 낮았다). 시뮬레이터는 사용자가 넣은 수량을 시험하는 곳이라 쓰지 않는다.
   *
   * <p>다 판 종목(원장 수량 0)은 뺀다. 원장에 없는 종목 · 원장을 못 읽은 때(빈 맵)는 저장한 값을 그대로 둔다.
   */
  public static List<MonthlyDividendSnapshotResponse> atCurrentQuantity(
      List<MonthlyDividendSnapshotResponse> rows, Map<UUID, Integer> currentQuantityByStockItem) {
    List<MonthlyDividendSnapshotResponse> result = new ArrayList<>();
    for (MonthlyDividendSnapshotResponse row : rows) {
      Integer current = currentQuantityByStockItem.get(row.stockItemId());
      if (current != null && current == 0) {
        continue;
      }
      result.add(
          current == null || row.heldQuantity() == null || current.equals(row.heldQuantity())
              ? row
              : row.withHeldQuantity(current));
    }
    return result;
  }

  /**
   * 최근 1 회 주당 배당 x 스냅샷 수량 &mdash; '최근' 기준 예상 월배당. 값이 없으면 0.
   *
   * <p>배당 내역의 다가올 배당과 대시보드의 다가올 배당이 같은 날 합계를 서로 다른 기준(최근 / 평균)으로만 보여 숫자가 달랐다(2026-10-13 사용자 지적: 10월
   * 17일분 N vs N). 두 화면이 평균 · 최근을 함께 보이도록 같은 계산을 여기 둔다.
   */
  public static BigDecimal latestMonthlyDividend(MonthlyDividendSnapshotResponse row) {
    if (row == null) {
      return BigDecimal.ZERO;
    }
    BigDecimal perShare =
        row.latestMonthlyDividendPerShare() != null
            ? row.latestMonthlyDividendPerShare()
            : BigDecimal.ZERO;
    long quantity = row.heldQuantity() != null ? row.heldQuantity().longValue() : 0L;
    return perShare.multiply(BigDecimal.valueOf(quantity));
  }

  public MonthlyDividendSimulatorSummaryView buildSimulatorSummary(
      List<MonthlyDividendSnapshotResponse> rows) {
    return buildSimulatorSummary(rows, Map.of());
  }

  /**
   * 시뮬레이터 스냅샷 목록의 합계/예상 수익 집계 + 최선 종목 선정. payoutWindowBySymbol(정규화된 심볼 -> MID_MONTH/MONTH_END)이
   * 주어지면 최근 월 배당금을 월중/월말로 나눠 함께 집계한다.
   */
  public MonthlyDividendSimulatorSummaryView buildSimulatorSummary(
      List<MonthlyDividendSnapshotResponse> rows, Map<String, String> payoutWindowBySymbol) {
    Map<String, String> windowBySymbol =
        payoutWindowBySymbol != null ? payoutWindowBySymbol : Map.of();
    BigDecimal totalLatestMonthlyDividend = BigDecimal.ZERO;
    BigDecimal totalLatestMonthlyDividendMidMonth = BigDecimal.ZERO;
    BigDecimal totalLatestMonthlyDividendMonthEnd = BigDecimal.ZERO;
    for (MonthlyDividendSnapshotResponse row : rows) {
      BigDecimal rowLatest =
          nz(row.latestMonthlyDividendPerShare())
              .multiply(
                  BigDecimal.valueOf(
                      row.heldQuantity() != null ? row.heldQuantity().longValue() : 0L));
      totalLatestMonthlyDividend = totalLatestMonthlyDividend.add(rowLatest);
      String symbol =
          row.stockItemSymbol() != null
              ? row.stockItemSymbol().trim().toUpperCase(Locale.ROOT)
              : null;
      String window = symbol != null ? windowBySymbol.get(symbol) : null;
      if ("MID_MONTH".equals(window)) {
        totalLatestMonthlyDividendMidMonth = totalLatestMonthlyDividendMidMonth.add(rowLatest);
      } else if ("MONTH_END".equals(window)) {
        totalLatestMonthlyDividendMonthEnd = totalLatestMonthlyDividendMonthEnd.add(rowLatest);
      }
    }
    BigDecimal totalBuyAmount =
        rows.stream()
            .map(row ->
                nz(row.averageBuyPrice())
                    .multiply(
                        BigDecimal.valueOf(
                            row.heldQuantity() != null ? row.heldQuantity().longValue() : 0L)))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal totalExpectedMonthlyDividend =
        rows.stream()
            .map(MonthlyDividendSnapshotResponse::expectedMonthlyDividend)
            .map(StockAmountUtil::nz)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    // 연 값은 <b>화면에 적히는 월 값</b>의 12 배여야 한다 - 실측 2026-09-11: 시뮬레이터는 원 단위로 자르기 전의
    // 합계에 12 를 곱해 36,000,001 를 냈는데, 화면의 월 값(3,000,000)에 12 를 곱하면 36,000,000 이다.
    // 배당 캘린더는 같은 자료로 ...048 을 적고 있어 두 화면이 1 원 달랐고, 시뮬레이터 안에서도 월x12 가 연과 안 맞았다
    // (과세표준은 200,000 x 12 = 2,400,000 인데 2,399,998 이었다).
    BigDecimal displayedMonthlyDividend =
        BigDecimal.valueOf(StockFormatUtil.displayWon(totalExpectedMonthlyDividend));
    BigDecimal totalExpectedAnnualDividend =
        displayedMonthlyDividend.multiply(BigDecimal.valueOf(12));
    // 배당 캘린더도 같은 값을 적는다. 거기서는 종목별 과세표준을 칸에 찍으므로 <b>보이는 값</b>을 더해야
    // 손으로 맞는다 - 두 화면이 같은 자료로 다른 수를 적으면 어느 쪽이 맞는지 화면으로는 알 수 없다
    // (예전에 배당 합계에서 1 원 어긋난 적이 있다). 그래서 여기도 행마다 반올림한 뒤 더한다.
    BigDecimal totalExpectedTaxableBaseAmount =
        rows.stream()
            .map(MonthlyDividendSnapshotResponse::expectedTaxableBaseAmount)
            .map(value -> BigDecimal.valueOf(StockFormatUtil.displayWon(value)))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal displayedMonthlyTaxableBase =
        BigDecimal.valueOf(StockFormatUtil.displayWon(totalExpectedTaxableBaseAmount));
    BigDecimal totalExpectedAnnualTaxableBaseAmount =
        displayedMonthlyTaxableBase.multiply(BigDecimal.valueOf(12));
    BigDecimal totalCurrentMarketValue =
        rows.stream()
            .map(MonthlyDividendSnapshotResponse::currentMarketValue)
            .map(StockAmountUtil::nz)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    BigDecimal portfolioExpectedAnnualYieldPct =
        nz(StockAmountUtil.percentOrNull(totalExpectedAnnualDividend, totalCurrentMarketValue, 2));

    MonthlyDividendSnapshotResponse bestChoice = resolveBestChoice(rows);
    return new MonthlyDividendSimulatorSummaryView(
        rows.size(),
        totalLatestMonthlyDividend,
        totalLatestMonthlyDividendMidMonth,
        totalLatestMonthlyDividendMonthEnd,
        totalExpectedMonthlyDividend,
        totalExpectedAnnualDividend,
        totalExpectedTaxableBaseAmount,
        totalExpectedAnnualTaxableBaseAmount,
        totalBuyAmount,
        totalCurrentMarketValue,
        portfolioExpectedAnnualYieldPct,
        bestChoice,
        comparisonRanks(rows));
  }

  /**
   * 비교 우위 순서 &mdash; 앞이 우위다. 예상 합산 수익률이 높은 순, 같으면 평단 기준 연배당 수익률 · 연배당 수익률이 높은 순, 그래도 같으면 과세표준 비중이
   * 낮은 순, 마지막은 종목코드.
   *
   * <p>"우선 검토 종목" 은 이 순서의 첫째고, 표의 순위 배지와 합산 수익률 열 정렬도 같은 순서를 쓴다 &mdash; 셋이 다른 비교기를 쓰면 1 위 배지가 정렬한
   * 표의 맨 위에 오지 않을 수 있다.
   */
  public static final Comparator<MonthlyDividendSnapshotResponse> COMPARISON_ORDER =
      Comparator.comparing(
              (MonthlyDividendSnapshotResponse row) -> nz(row.expectedCombinedReturnPct()),
              Comparator.reverseOrder())
          .thenComparing(
              (MonthlyDividendSnapshotResponse row) -> nz(row.expectedAnnualYieldOnCostPct()),
              Comparator.reverseOrder())
          .thenComparing(
              (MonthlyDividendSnapshotResponse row) -> nz(row.expectedAnnualYieldPct()),
              Comparator.reverseOrder())
          .thenComparing(
              (MonthlyDividendSnapshotResponse row) -> nz(row.averageTaxableBaseRatio1y()))
          .thenComparing(
              (MonthlyDividendSnapshotResponse row) -> safeString(row.stockItemSymbol()),
              String.CASE_INSENSITIVE_ORDER);

  private MonthlyDividendSnapshotResponse resolveBestChoice(
      List<MonthlyDividendSnapshotResponse> rows) {
    if (rows == null || rows.isEmpty()) {
      return null;
    }

    return rows.stream().min(COMPARISON_ORDER).orElse(null);
  }

  /**
   * 스냅샷 id 별 비교 우위 순위(1 부터). 순위를 매기는 행 집합은 "우선 검토 종목" 과 같다(화면의 필터를 거친 행).
   *
   * <p>2026-09-17 까지 화면은 1 위 하나만 말했다 &mdash; 사용자 요청: "비교 우위를 최상 1 개만 표시하는데 순위를 확인할 수 있으면".
   */
  static Map<UUID, Integer> comparisonRanks(List<MonthlyDividendSnapshotResponse> rows) {
    Map<UUID, Integer> ranks = new LinkedHashMap<>();
    if (rows == null) {
      return ranks;
    }
    List<MonthlyDividendSnapshotResponse> ordered =
        rows.stream().filter(Objects::nonNull).sorted(COMPARISON_ORDER).toList();
    int rank = 0;
    for (MonthlyDividendSnapshotResponse row : ordered) {
      rank++;
      if (row.id() != null) {
        ranks.putIfAbsent(row.id(), rank);
      }
    }
    return ranks;
  }

  private static String safeString(String value) {
    return value != null ? value : "";
  }
}
