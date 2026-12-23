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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Account;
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

/** 지수 시세가 하루 늦은 날에도 지수 비교가 열린다. 값은 모두 지어낸 것이다. */
@ExtendWith(MockitoExtension.class)
class IndexComparisonLateIndexPriceTest {

  private static final LocalDate INDEX_LAST_DATE = LocalDate.of(2025, 6, 2);

  @Mock private AccountRepository accountRepository;
  @Mock private TradeRepository tradeRepository;
  @Mock private DividendRepository dividendRepository;
  @Mock private MonthlyDividendProfileRepository monthlyDividendProfileRepository;
  @Mock private MonthlyDividendPayoutQuery monthlyDividendPayoutQuery;
  @Mock private StockItemRepository stockItemRepository;
  @Mock private StockItemTagRepository stockItemTagRepository;
  @Mock private StockPriceService stockPriceService;

  @InjectMocks private IndexComparisonService service;

  @Test
  void 지수의_마지막_날보다_늦게_상장한_종목은_건너뛴다() {
    UUID userId = UUID.randomUUID();
    Account account = new Account();
    account.setId(UUID.randomUUID());
    account.setName("견본 계좌");
    StockItem index = item("견본 지수");
    StockItem listedToday = item("견본 새 종목");
    MonthlyDividendProfile profile = new MonthlyDividendProfile();
    profile.setStockItemId(listedToday.getId());
    Trade buy = new Trade();
    buy.setAccountId(account.getId());
    buy.setStockItemId(listedToday.getId());
    buy.setType(TradeType.BUY);
    buy.setQuantity(10);
    buy.setPrice(new BigDecimal("1000"));
    buy.setTradeDate(Instant.parse("2025-06-03T03:00:00Z"));

    when(accountRepository.findByUserId(userId)).thenReturn(List.of(account));
    when(monthlyDividendProfileRepository.findAllByOrderByDisplayOrderAscUpdatedDateDesc())
        .thenReturn(List.of(profile));
    when(stockItemRepository.findBySymbol(any())).thenReturn(index);
    when(stockItemRepository.findAllById(any())).thenReturn(List.of(listedToday));
    when(tradeRepository.findByAccountIdInAndStockItemIdIn(any(), any())).thenReturn(List.of(buy));
    when(stockPriceService.getRawClosePricesForItems(any(), any()))
        .thenReturn(
            Map.of(
                index.getId(),
                List.of(price(index, INDEX_LAST_DATE.minusDays(3)), price(index, INDEX_LAST_DATE)),
                listedToday.getId(),
                List.of(price(listedToday, INDEX_LAST_DATE.plusDays(1)))));

    assertThat(service.compare(userId, true).items()).isEmpty();
  }

  private static StockItem item(String name) {
    StockItem item = new StockItem();
    item.setId(UUID.randomUUID());
    item.setName(name);
    return item;
  }

  private static StockDailyClosePrice price(StockItem item, LocalDate date) {
    return new StockDailyClosePrice(item.getId(), date, new BigDecimal("1000"));
  }
}
