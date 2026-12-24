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
import net.luversof.api.stock.domain.MonthlyDividendProfile;
import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.api.stock.domain.StockItem;
import net.luversof.api.stock.domain.StockItemTag;
import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.repository.AccountRepository;
import net.luversof.api.stock.repository.DividendRepository;
import net.luversof.api.stock.repository.MonthlyDividendPayoutQuery;
import net.luversof.api.stock.repository.MonthlyDividendProfileRepository;
import net.luversof.api.stock.repository.StockItemRepository;
import net.luversof.api.stock.repository.StockItemTagRepository;
import net.luversof.api.stock.repository.TradeRepository;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.Item;

/** 월배당 목록 밖의 보유 종목과 견줄 개별 주식. 값은 모두 지어낸 것이다. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IndexComparisonStocksTest {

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
  private final Account account = new Account();
  private final StockItem index = item("지수");
  private final StockItem mine = item("견본전자");
  private final StockItem peer = item("견본화학");
  private final StockItem stopped = item("견본정지");
  private final StockItem marketEtf = item("KODEX 견본");
  private final StockItem monthly = item("견본 월배당");

  @BeforeEach
  void setUp() {
    account.setId(UUID.randomUUID());
    account.setName("견본 계좌");
    MonthlyDividendProfile profile = new MonthlyDividendProfile();
    profile.setStockItemId(monthly.getId());
    when(accountRepository.findByUserId(userId)).thenReturn(List.of(account));
    when(monthlyDividendProfileRepository.findAllByOrderByDisplayOrderAscUpdatedDateDesc())
        .thenReturn(List.of(profile));
    when(stockItemRepository.findBySymbol(IndexComparisonService.INDEX_SYMBOL)).thenReturn(index);
    when(stockItemTagRepository.findByTag(any()))
        .thenReturn(List.of(tag(peer), tag(stopped), tag(marketEtf)));
    when(stockItemRepository.findAllById(any()))
        .thenAnswer(call -> {
          var ids = new java.util.HashSet<UUID>();
          call.<Iterable<UUID>>getArgument(0).forEach(ids::add);
          return List.of(mine, peer, stopped, marketEtf, monthly).stream()
              .filter(item -> ids.contains(item.getId()))
              .toList();
        });
    when(dividendRepository.findByAccountIdInAndStockItemIdIn(any(), any())).thenReturn(List.of());
    when(stockPriceService.getRawClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                index.getId(),
                List.of(
                    price(index, "2024-03-04", 100),
                    price(index, "2025-03-04", 100),
                    price(index, "2026-03-04", 120))));
    when(stockPriceService.getAdjustedClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                mine.getId(), year(mine, 100, 150),
                peer.getId(), year(peer, 100, 110),
                marketEtf.getId(), year(marketEtf, 100, 105),
                monthly.getId(), year(monthly, 100, 90),
                stopped.getId(),
                    List.of(price(stopped, "2025-03-04", 100), price(stopped, "2025-09-01", 90))));
  }

  @Test
  void 가진_개별_주식과_견줄_상대를_함께_준다() {
    when(tradeRepository.findByAccountId(account.getId()))
        .thenReturn(
            List.of(buy(mine, "2025-03-04T03:00:00Z"), buy(monthly, "2025-03-04T03:00:00Z")));

    List<Item> stocks = service.stocks(userId, true);

    assertThat(stocks)
        .as("월배당 종목 · 시세가 끊긴 종목 · 가지지 않은 ETF 는 뺀다")
        .extracting(Item::name)
        .containsExactly("견본전자", "견본화학");
    Item held = stocks.get(0);
    assertThat(held.kind()).isEqualTo("STOCK");
    assertThat(held.money().value()).isEqualByComparingTo("1500");
    assertThat(held.money().indexValue()).isEqualByComparingTo("1200");
    assertThat(held.periods())
        .filteredOn(period -> period.months() == 12)
        .singleElement()
        .satisfies(period -> {
          assertThat(period.returnPct()).isEqualByComparingTo("50");
          assertThat(period.indexReturnPct()).isEqualByComparingTo("20");
        });
    assertThat(stocks.get(1).money()).isNull();
  }

  @Test
  void 기간_안의_최대_하락은_일별_종가로_세고_기간_밖의_고점은_뺀다() {
    when(tradeRepository.findByAccountId(account.getId()))
        .thenReturn(List.of(buy(mine, "2025-03-04T03:00:00Z")));
    when(stockPriceService.getAdjustedClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                mine.getId(),
                List.of(
                    price(mine, "2024-12-02", 900),
                    price(mine, "2025-03-04", 100),
                    price(mine, "2025-06-02", 200),
                    price(mine, "2025-06-03", 120),
                    price(mine, "2025-06-04", 190),
                    price(mine, "2026-03-04", 180)),
                peer.getId(),
                List.of(price(peer, "2025-09-01", 100), price(peer, "2026-03-04", 50))));

    var year =
        service.stocks(userId, true).get(0).periods().stream()
            .filter(period -> period.months() == 12)
            .findFirst()
            .orElseThrow();

    assertThat(year.drawdownPct()).isEqualByComparingTo("-40");
    assertThat(year.indexDrawdownPct()).isZero();
    assertThat(service.stocks(userId, true).get(1).periods())
        .filteredOn(period -> period.months() == 12)
        .allSatisfy(period -> assertThat(period.drawdownPct()).as("1 년이 안 된 종목").isNull());
  }

  @Test
  void 배당을_빼면_배당을_뺀_지수와_견준다() {
    StockItem priceIndex = item("배당 뺀 지수");
    when(stockItemRepository.findBySymbol(IndexComparisonService.PRICE_INDEX_SYMBOL))
        .thenReturn(priceIndex);
    when(stockPriceService.getRawClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                priceIndex.getId(),
                List.of(
                    price(priceIndex, "2024-03-04", 100),
                    price(priceIndex, "2025-03-04", 100),
                    price(priceIndex, "2026-03-04", 115))));

    assertThat(service.stocks(userId, false).get(0).periods())
        .filteredOn(period -> period.months() == 12)
        .singleElement()
        .satisfies(period -> assertThat(period.indexReturnPct()).isEqualByComparingTo("15"));
  }

  @Test
  void 가진_종목은_ETF_라도_싣고_종류는_따로_둔다() {
    when(tradeRepository.findByAccountId(account.getId()))
        .thenReturn(List.of(buy(marketEtf, "2025-03-04T03:00:00Z")));

    assertThat(service.stocks(userId, true))
        .filteredOn(item -> item.money() != null)
        .singleElement()
        .satisfies(item -> assertThat(item.kind()).isEqualTo("OTHER"));
  }

  @Test
  void 지수보다_먼저_산_종목은_지수였다면_값을_비운다() {
    when(tradeRepository.findByAccountId(account.getId()))
        .thenReturn(List.of(buy(mine, "2020-03-04T03:00:00Z")));

    assertThat(service.stocks(userId, true).get(0).money().indexValue()).isNull();
  }

  private static List<StockDailyClosePrice> year(StockItem item, int from, int to) {
    return List.of(price(item, "2025-03-04", from), price(item, "2026-03-04", to));
  }

  private Trade buy(StockItem item, String at) {
    Trade buy = new Trade();
    buy.setAccountId(account.getId());
    buy.setStockItemId(item.getId());
    buy.setType(TradeType.BUY);
    buy.setQuantity(10);
    buy.setPrice(new BigDecimal("100"));
    buy.setTradeDate(Instant.parse(at));
    return buy;
  }

  private static StockItemTag tag(StockItem item) {
    StockItemTag tag = new StockItemTag();
    tag.setStockItemId(item.getId());
    return tag;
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
