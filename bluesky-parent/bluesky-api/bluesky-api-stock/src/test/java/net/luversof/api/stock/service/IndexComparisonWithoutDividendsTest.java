package net.luversof.api.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Account;
import net.luversof.api.stock.domain.Dividend;
import net.luversof.api.stock.domain.MonthlyDividendPayout;
import net.luversof.api.stock.domain.MonthlyDividendProfile;
import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.api.stock.domain.StockItem;
import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.repository.AccountRepository;
import net.luversof.api.stock.repository.DividendRepository;
import net.luversof.api.stock.repository.MonthlyDividendPayoutQuery;
import net.luversof.api.stock.repository.MonthlyDividendProfileRepository;
import net.luversof.api.stock.repository.StockItemRepository;
import net.luversof.api.stock.repository.StockItemTagRepository;
import net.luversof.api.stock.repository.TradeRepository;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse;

/** 지수 비교에서 배당을 뺀 쪽(dividends=false). 값은 모두 지어낸 것이다. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IndexComparisonWithoutDividendsTest {

  @Mock private AccountRepository accountRepository;
  @Mock private TradeRepository tradeRepository;
  @Mock private DividendRepository dividendRepository;
  @Mock private MonthlyDividendProfileRepository monthlyDividendProfileRepository;
  @Mock private MonthlyDividendPayoutQuery monthlyDividendPayoutQuery;
  @Mock private StockItemRepository stockItemRepository;
  @Mock private StockItemTagRepository stockItemTagRepository;
  @Mock private StockPriceService stockPriceService;

  @InjectMocks private IndexComparisonService service;

  private final UUID userId = UUID.randomUUID();
  private final StockItem totalReturnIndex = item("배당을 더한 지수");
  private final StockItem priceIndex = item("배당을 뺀 지수");
  private final StockItem etf = item("견본 종목");

  @BeforeEach
  void setUp() {
    Account account = new Account();
    account.setId(UUID.randomUUID());
    account.setName("견본 계좌");
    MonthlyDividendProfile profile = new MonthlyDividendProfile();
    profile.setStockItemId(etf.getId());
    Trade buy = new Trade();
    buy.setAccountId(account.getId());
    buy.setStockItemId(etf.getId());
    buy.setType(TradeType.BUY);
    buy.setQuantity(10);
    buy.setPrice(new BigDecimal("1000"));
    buy.setTradeDate(Instant.parse("2025-01-02T03:00:00Z"));
    Dividend dividend = new Dividend();
    dividend.setAccountId(account.getId());
    dividend.setStockItemId(etf.getId());
    dividend.setGrossAmount(new BigDecimal("500"));
    dividend.setPayDate(Instant.parse("2025-02-04T03:00:00Z"));
    MonthlyDividendPayout payout = new MonthlyDividendPayout();
    payout.setStockItemId(etf.getId());
    payout.setRecordDate(LocalDate.parse("2025-02-04"));
    payout.setDividendAmountPerShare(new BigDecimal("50"));

    when(accountRepository.findByUserId(userId)).thenReturn(List.of(account));
    when(monthlyDividendProfileRepository.findAllByOrderByDisplayOrderAscUpdatedDateDesc())
        .thenReturn(List.of(profile));
    when(stockItemRepository.findBySymbol(IndexComparisonService.INDEX_SYMBOL))
        .thenReturn(totalReturnIndex);
    when(stockItemRepository.findBySymbol(IndexComparisonService.PRICE_INDEX_SYMBOL))
        .thenReturn(priceIndex);
    when(stockItemRepository.findAllById(any())).thenReturn(List.of(etf));
    when(tradeRepository.findByAccountIdInAndStockItemIdIn(any(), any())).thenReturn(List.of(buy));
    when(dividendRepository.findByAccountIdInAndStockItemIdIn(any(), any()))
        .thenReturn(List.of(dividend));
    when(monthlyDividendPayoutQuery.findByStockItemIdInOrderByPayDateDescRecordDateDesc(any()))
        .thenReturn(List.of(payout));
  }

  @Test
  void 종목과_지수_모두_시세만_센다() {
    prices(List.of(price(priceIndex, "2025-01-02", 100), price(priceIndex, "2025-03-03", 120)));

    var with = service.compare(userId, true).items().get(0);
    var without = service.compare(userId, false).items().get(0);

    // 배당을 더하면 받은 500 원만큼 지수를 판 것으로 세고, 빼면 지수 수량이 그대로다.
    assertThat(with.money().dividends()).isEqualByComparingTo("500");
    assertThat(with.money().indexValue()).isEqualByComparingTo("12350");
    assertThat(without.money().dividends()).isZero();
    assertThat(without.money().indexValue()).isEqualByComparingTo("12000");
    assertThat(without.money().value()).isEqualByComparingTo(with.money().value());

    assertThat(without.startDate()).isEqualTo(with.startDate());
    assertThat(without.totalReturnPct()).isEqualByComparingTo("-10");
    assertThat(with.totalReturnPct()).isEqualByComparingTo("-5.5");
    assertThat(without.totalSplit().payoutPct()).isZero();
    assertThat(without.indexTotalReturnPct()).isEqualByComparingTo("20");
  }

  /** 시장 ETF 는 분배금 이력이 없어 배당을 더한 값은 수정 종가, 뺀 값은 원주가로 센다. */
  @Test
  void 시장_ETF_는_수정_종가와_원주가로_센다() {
    prices(List.of(price(priceIndex, "2025-01-02", 100), price(priceIndex, "2025-03-03", 120)));
    MarketEtf first = MarketEtf.ALL.get(0);
    StockItem market = item("견본 시장");
    market.setSymbol(first.symbol());
    when(stockItemRepository.findBySymbolIn(any())).thenReturn(List.of(market));
    when(stockPriceService.getAdjustedClosePricesForItems(
            market.getId().toString(), MarketEtf.FIRST_DATE))
        .thenReturn(
            Map.of(
                market.getId(),
                List.of(price(market, "2025-01-02", 90), price(market, "2025-03-03", 99))));
    when(stockPriceService.getRawClosePricesForItems(
            market.getId().toString(), MarketEtf.FIRST_DATE))
        .thenReturn(
            Map.of(
                market.getId(),
                List.of(price(market, "2025-01-02", 100), price(market, "2025-03-03", 99))));

    var with = service.compare(userId, true).markets();
    var without = service.compare(userId, false).markets();

    assertThat(with).hasSize(1);
    assertThat(with.get(0).kind()).isEqualTo(first.kind());
    assertThat(with.get(0).stockItemId()).as("종목 상세로 잇는다").isEqualTo(market.getId());
    assertThat(with.get(0).totalReturnPct()).isEqualByComparingTo("10");
    assertThat(without.get(0).totalReturnPct()).isEqualByComparingTo("-1");
    // 1 월에 10,000 원, 2 월에 배당 500 원을 뺀다(그날 시세가 없으면 앞날 90 원으로)
    assertThat(service.compare(userId, true).alternatives().get(0).values().get(etf.getId()))
        .isEqualByComparingTo("10450");
    assertThat(service.compare(userId, false).alternatives().get(0).values().get(etf.getId()))
        .isEqualByComparingTo("9900");
  }

  @Test
  void 지수_시세가_첫_매수보다_늦게_시작하면_비교하지_않는다() {
    prices(List.of(price(priceIndex, "2025-02-03", 100), price(priceIndex, "2025-03-03", 120)));

    assertThat(service.compare(userId, false).asOf()).isNull();
    assertThat(service.compare(userId, true).asOf()).isEqualTo("2025-03-03");
  }

  @Test
  void 지수_시세가_상장일을_덮지_못하면_상장_뒤를_견준_값만_비운다() {
    when(stockPriceService.getRawClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                priceIndex.getId(),
                List.of(price(priceIndex, "2025-01-02", 100), price(priceIndex, "2025-03-03", 120)),
                etf.getId(),
                List.of(
                    price(etf, "2024-12-02", 1000),
                    price(etf, "2025-01-02", 1000),
                    price(etf, "2025-03-03", 900))));

    var item = service.compare(userId, false).items().get(0);

    assertThat(item.indexTotalReturnPct()).isNull();
    assertThat(item.indexMaxDrawdownPct()).isNull();
    assertThat(item.indexCurrentDrawdownPct()).isNull();
    assertThat(item.upCapturePct()).isNull();
    assertThat(item.totalReturnPct()).isEqualByComparingTo("-10");
    assertThat(item.money().indexValue()).isEqualByComparingTo("12000");
  }

  @Test
  void 보유하지_않은_종목은_내_돈_없이_따로_싣는다() {
    StockItem other = item("견본 미보유");
    MonthlyDividendProfile held = new MonthlyDividendProfile();
    held.setStockItemId(etf.getId());
    MonthlyDividendProfile notHeld = new MonthlyDividendProfile();
    notHeld.setStockItemId(other.getId());
    when(monthlyDividendProfileRepository.findAllByOrderByDisplayOrderAscUpdatedDateDesc())
        .thenReturn(List.of(held, notHeld));
    when(stockItemRepository.findAllById(any())).thenReturn(List.of(etf, other));
    when(stockPriceService.getRawClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                totalReturnIndex.getId(),
                List.of(
                    price(totalReturnIndex, "2025-01-02", 100),
                    price(totalReturnIndex, "2025-03-03", 130)),
                etf.getId(),
                List.of(price(etf, "2025-01-02", 1000), price(etf, "2025-03-03", 900)),
                other.getId(),
                List.of(price(other, "2025-01-02", 1000), price(other, "2025-03-03", 1500))));

    var comparison = service.compare(userId, true);

    assertThat(comparison.items())
        .extracting(IndexComparisonResponse.Item::name)
        .containsExactly("견본 종목");
    var item = comparison.others().get(0);
    assertThat(comparison.others()).hasSize(1);
    assertThat(item.name()).isEqualTo("견본 미보유");
    assertThat(item.totalReturnPct()).isEqualByComparingTo("50");
    assertThat(item.points()).isNotEmpty();
    assertThat(item.money()).isNull();
    // 내 손익 흐름에는 끼지 않는다
    assertThat(comparison.moneyPoints().get(comparison.moneyPoints().size() - 1).profit())
        .isEqualByComparingTo(
            comparison
                .items()
                .get(0)
                .money()
                .value()
                .subtract(comparison.items().get(0).money().paid())
                .add(comparison.items().get(0).money().dividends()));
  }

  @Test
  void 손익_흐름은_월배당_목록_밖의_보유_종목까지_더한다() {
    prices(List.of(price(priceIndex, "2025-01-02", 100), price(priceIndex, "2025-03-03", 120)));
    StockItem stock = item("견본전자");
    when(tradeRepository.findByAccountId(any()))
        .thenReturn(List.of(buy(stock, "2025-01-02T03:00:00Z")));
    when(stockPriceService.getAdjustedClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                stock.getId(),
                List.of(price(stock, "2025-01-02", 1000), price(stock, "2025-03-03", 1500))));

    var last = service.compare(userId, false).moneyPoints().getLast();
    // 월배당 종목 -1,000 원 + 개별 주식 +5,000 원. 지수였다면 두 번 산 20,000 원이 20% 오른다.
    assertThat(last.profit()).isEqualByComparingTo("4000");
    assertThat(last.indexProfit()).isEqualByComparingTo("4000");

    when(tradeRepository.findByAccountId(any()))
        .thenReturn(List.of(buy(stock, "2024-01-02T03:00:00Z")));
    assertThat(service.compare(userId, false).moneyPoints().getLast().profit())
        .as("지수보다 먼저 산 종목은 손익 표처럼 뺀다")
        .isEqualByComparingTo("-1000");
  }

  private static Trade buy(StockItem item, String at) {
    Trade buy = new Trade();
    buy.setAccountId(UUID.randomUUID());
    buy.setStockItemId(item.getId());
    buy.setType(TradeType.BUY);
    buy.setQuantity(10);
    buy.setPrice(new BigDecimal("1000"));
    buy.setTradeDate(Instant.parse(at));
    return buy;
  }

  private void prices(List<StockDailyClosePrice> priceIndexPrices) {
    when(stockPriceService.getRawClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                totalReturnIndex.getId(),
                List.of(
                    price(totalReturnIndex, "2025-01-02", 100),
                    price(totalReturnIndex, "2025-02-04", 100),
                    price(totalReturnIndex, "2025-03-03", 130)),
                priceIndex.getId(),
                priceIndexPrices,
                etf.getId(),
                List.of(
                    price(etf, "2025-01-02", 1000),
                    price(etf, "2025-02-03", 1000),
                    price(etf, "2025-03-03", 900))));
  }

  private static StockItem item(String name) {
    StockItem item = new StockItem();
    item.setId(UUID.randomUUID());
    item.setName(name);
    return item;
  }

  private static StockDailyClosePrice price(StockItem item, String date, int price) {
    return new StockDailyClosePrice(item.getId(), LocalDate.parse(date), BigDecimal.valueOf(price));
  }
}
