package net.luversof.api.stock.service;

import static net.luversof.api.stock.util.StockMath.nz;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import io.github.luversof.boot.uuid.UuidGeneratorUtil;
import net.luversof.api.stock.constant.DelistedStocks;
import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Account;
import net.luversof.api.stock.domain.Dividend;
import net.luversof.api.stock.domain.MonthlyDividendProfile;
import net.luversof.api.stock.domain.MonthlyDividendSnapshot;
import net.luversof.api.stock.domain.StockItem;
import net.luversof.api.stock.domain.StockItemTag;
import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.repository.DividendRepository;
import net.luversof.api.stock.repository.MonthlyDividendProfileRepository;
import net.luversof.api.stock.repository.MonthlyDividendSnapshotRepository;
import net.luversof.api.stock.repository.StockItemRepository;
import net.luversof.api.stock.repository.StockItemTagRepository;
import net.luversof.api.stock.repository.TradeRepository;
import net.luversof.api.stock.service.analysis.StockAnalysisService;
import net.luversof.api.stock.web.dto.response.LedgerImportResult;
import net.luversof.app.google.stock.domain.GoogleSheetDividend;
import net.luversof.app.google.stock.domain.GoogleSheetStockItem;
import net.luversof.app.google.stock.domain.GoogleSheetTrade;
import net.luversof.app.google.stock.service.StockGoogleSheetService;

@Service
@Transactional
public class StockAdminService {

  private static final Logger log = LoggerFactory.getLogger(StockAdminService.class);

  @Autowired private StockGoogleSheetService stockGoogleSheetService;

  @Autowired private StockItemRepository stockItemRepository;

  @Autowired private StockItemTagRepository stockItemTagRepository;

  @Autowired private TradeRepository tradeRepository;

  @Autowired private DividendRepository dividendRepository;

  @Autowired private MonthlyDividendProfileRepository monthlyDividendProfileRepository;

  @Autowired private MonthlyDividendSnapshotRepository monthlyDividendSnapshotRepository;

  @Autowired private MonthlyDividendPayoutService monthlyDividendPayoutService;

  @Autowired private AccountService accountService;

  @Autowired private JdbcTemplate jdbcTemplate;

  // 이름은 모든 사용자가 함께 쓰고 매매 · 배당 가져오기가 이름으로 종목을 맞춘다. 다른 사용자가 원장에 가진 종목의 이름을
  // 바꾸면 그 사용자의 다음 가져오기에서 행이 빠지므로, 부르는 사용자만 쓰는 종목일 때만 바꾼다(ETF 개명은 그대로 따라간다).
  private static final String INSERT_STOCK_ITEM_SQL =
      """
      INSERT INTO "StockItem" (id, symbol, name, market)
      VALUES (?, ?, ?, ?)
      ON CONFLICT (symbol)
      DO UPDATE SET name = EXCLUDED.name
      WHERE NOT EXISTS (
        SELECT 1 FROM "Account" a
         WHERE a.user_id <> ?
           AND (EXISTS (SELECT 1 FROM "Trade" t
                         WHERE t.account_id = a.id AND t."stockItem_id" = "StockItem".id)
             OR EXISTS (SELECT 1 FROM "Dividend" d
                         WHERE d.account_id = a.id AND d."stockItem_id" = "StockItem".id)))
      """;

  private static final ZoneId KST = ZoneId.of("Asia/Seoul");
  private static final List<DateTimeFormatter> DATE_FORMATTERS =
      List.of(
          DateTimeFormatter.ofPattern("yyyy. M. d"),
          DateTimeFormatter.ofPattern("yyyy-M-d"),
          DateTimeFormatter.ISO_LOCAL_DATE);

  @CacheEvict(value = "stockItems", allEntries = true)
  public int stockItemBulkInsert(UUID userId) {
    var googleSheetStockItemList = stockGoogleSheetService.getGoogleSheetStockItemList(userId);
    var allStockItems = new ArrayList<>(googleSheetStockItemList);

    for (var delistedStock : DelistedStocks.values()) {
      var googleSheetStockItem = new GoogleSheetStockItem();
      googleSheetStockItem.set종목이름(delistedStock.name());
      googleSheetStockItem.set종목코드(delistedStock.getSymbol());
      googleSheetStockItem.set현재가(BigDecimal.ZERO);
      allStockItems.add(googleSheetStockItem);
    }

    var stockItemList =
        allStockItems.stream()
            .map(this::toStockItem)
            .filter(item -> item.getName() != null)
            .collect(Collectors.toList());

    jdbcTemplate.batchUpdate(
        INSERT_STOCK_ITEM_SQL,
        stockItemList,
        stockItemList.size(),
        (ps, item) -> {
          item.setId(UuidGeneratorUtil.getUuid());
          ps.setObject(1, item.getId());
          ps.setString(2, item.getSymbol());
          ps.setString(3, item.getName());
          ps.setString(4, item.getMarket());
          ps.setObject(5, userId);
        });

    var savedStockItemList =
        StreamSupport.stream(stockItemRepository.findAll().spliterator(), false).toList();

    syncStockItemTags(googleSheetStockItemList, savedStockItemList);

    // 시세는 시세 갱신 작업이 따로 채운다 - 여기서는 저장한 종목 수만 돌려준다.
    return savedStockItemList.size();
  }

  /**
   * 시트의 거래를 통째로 다시 넣는다.
   *
   * <p>매핑에 실패한 행은 예전에도 지금도 버려지지만, 이제는 <b>몇 행이 버려졌는지</b> 를 돌려준다. 특히 종목명을 못 찾은 행은 {@code log.debug} 한
   * 줄만 남기고 사라져 운영에서는 흔적이 없었다.
   */
  public LedgerImportResult tradeBulkInsert(UUID userId) {
    lockLedgerImport("trade", userId);
    int existingCount = countLedgerRows("Trade", userId);

    var stockItemList =
        StreamSupport.stream(stockItemRepository.findAll().spliterator(), false).toList();
    var googleSheetsTradeList = stockGoogleSheetService.getGoogleSheetTradeList(userId);
    var importableGoogleSheetsTradeList =
        googleSheetsTradeList.stream().filter(this::hasTradePriceAndQuantity).toList();

    var accountMap = new HashMap<String, UUID>();
    var existingAccounts = accountService.findByUserId(userId);

    existingAccounts.forEach(account -> accountMap.put(account.getName(), account.getId()));

    // 계좌 이름은 앞뒤 공백을 다듬어 맞춘다 - 배당 가져오기(prepareAccountMap)와 같은 규칙. 예전엔 거래 쪽만 그대로 써서
    // 시트 한 칸에 공백이 붙으면 같은 계좌가 하나 더 만들어질 수 있었다(2026-10-21 정리, 지금 계좌 6 개는 공백 없음 확인).
    importableGoogleSheetsTradeList.stream()
        .map(GoogleSheetTrade::get계좌)
        .filter(accountName -> accountName != null && !accountName.isBlank())
        .map(String::trim)
        .distinct()
        .filter(accountName -> !accountMap.containsKey(accountName))
        .forEach(accountName -> {
          var newAccount = new Account();
          newAccount.setUserId(userId);
          newAccount.setName(accountName);
          var savedAccount = accountService.createAccount(newAccount);
          accountMap.put(accountName, savedAccount.getId());
          log.debug("Created new account: {} with id: {}", accountName, savedAccount.getId());
        });

    // 종목을 못 찾아 버린 이름을 모은다. 이름이 바뀌기만 해도 그 종목 거래가 전부 사라지므로,
    // 몇 행이 어떤 이름 때문에 빠졌는지가 이 작업의 가장 중요한 결과다.
    var unknownStockNames = new LinkedHashSet<String>();
    var tradeList =
        importableGoogleSheetsTradeList.stream()
            .map(t -> {
              Trade trade = toTrade(t, accountMap, stockItemList);
              // 계좌 때문에 버린 행은 종목 이름 탓이 아니다 - 종목을 정말 못 찾았을 때만 모르는 이름에 담는다.
              if (trade == null
                  && t.get종목() != null
                  && stockItemList.stream().noneMatch(s -> sameStockName(s.getName(), t.get종목()))) {
                unknownStockNames.add(t.get종목());
              }
              return trade;
            })
            .filter(Objects::nonNull)
            .toList();

    int skippedTradeCount = googleSheetsTradeList.size() - importableGoogleSheetsTradeList.size();
    if (skippedTradeCount > 0) {
      log.debug("Skipped {} trade rows without price or quantity", skippedTradeCount);
    }

    requireUsableImport("trade", existingCount, googleSheetsTradeList.size(), tradeList.size());
    // 이 사용자 계좌의 거래만 지운다 - 예전 deleteAll 은 다른 사용자 거래까지 지웠다(2026-10-27 감사).
    // 시트를 다 읽고 쓸 만한지 본 뒤에 지운다(2026-11-02 사용자 결정 P0) - 예전엔 먼저 지우고 읽어, 시트 읽기가 실패하면 빈 목록이
    // 그대로 들어가 원장이 빈 채로 저장되고 화면은 성공이라 적었다.
    accountService.findByUserId(userId).forEach(a -> tradeRepository.deleteByAccountId(a.getId()));
    tradeRepository.saveAll(tradeList);
    var result =
        new LedgerImportResult(
            googleSheetsTradeList.size(), tradeList.size(), List.copyOf(unknownStockNames));
    logImport("trade", result);
    return result;
  }

  /**
   * 같은 사용자의 같은 가져오기를 한 번에 하나만 - 트랜잭션이 끝날 때 풀린다. 잠금이 없으면 두 요청이 차례로 지운 뒤 둘 다 넣어 원장이 두 배가
   * 됐다(2026-11-02 검토).
   */
  private void lockLedgerImport(String kind, UUID userId) {
    jdbcTemplate.query("SELECT pg_advisory_xact_lock(hashtext(?))", rs -> {}, kind + ":" + userId);
  }

  private int countLedgerRows(String table, UUID userId) {
    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM \""
                + table
                + "\" WHERE account_id IN (SELECT id FROM \"Account\" WHERE user_id = ?)",
            Integer.class,
            userId);
    return count == null ? 0 : count;
  }

  /**
   * 지우기 전에 이번 가져오기가 쓸 만한지 본다. 들어갈 행이 없거나 지금 원장의 절반도 안 되면 멈춘다 - 시트 읽기 실패(빈 목록) · 머리글 이름 바뀜(모든 행이
   * 걸러짐) · 범위 잘못 등. 지우기 전에 던지므로 원장은 그대로다.
   */
  static void requireUsableImport(
      String kind, int existingCount, int sourceCount, int importCount) {
    if (importCount == 0 || (existingCount > 0 && importCount * 2 < existingCount)) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.CONFLICT,
          kind
              + " import stopped before deleting: sheet rows "
              + sourceCount
              + ", importable "
              + importCount
              + ", current ledger "
              + existingCount
              + " (sheet read failure, renamed headers or wrong range?)");
    }
  }

  /** 종목 이름은 앞뒤 공백을 다듬어 맞춘다 - 배당 가져오기(prepareStockItemMap)와 같은 규칙. */
  static boolean sameStockName(String stockItemName, String sheetName) {
    return stockItemName != null
        && sheetName != null
        && stockItemName.trim().equals(sheetName.trim());
  }

  /** 버려진 행이 있으면 한 줄로 남긴다. 없으면 INFO 로 "전부 들어갔다" 는 사실을 남긴다. */
  private void logImport(String kind, LedgerImportResult result) {
    if (result.droppedCount() <= 0) {
      log.info("{} import finished: {} rows, none dropped", kind, result.sourceRowCount());
      return;
    }
    log.warn(
        "{} import dropped rows: {}/{} not imported, unknown stock names = {}",
        kind,
        result.droppedCount(),
        result.sourceRowCount(),
        result.unknownStockNames());
  }

  /** 시트의 배당을 통째로 다시 넣는다. 거래와 같은 이유로 버려진 행 수를 돌려준다. */
  public LedgerImportResult dividendBulkInsert(UUID userId) {
    lockLedgerImport("dividend", userId);
    int existingCount = countLedgerRows("Dividend", userId);

    var googleSheetsDividendList = stockGoogleSheetService.getGoogleSheetDividendList(userId);

    var accountMap = prepareAccountMap(userId, googleSheetsDividendList);
    var stockItemMap = prepareStockItemMap();

    var unknownStockNames = new LinkedHashSet<String>();
    var dividends =
        googleSheetsDividendList.stream()
            .map(googleSheetsDividend -> {
              Dividend dividend = toDividend(googleSheetsDividend, accountMap, stockItemMap);
              if (dividend == null && googleSheetsDividend.get종목() != null) {
                unknownStockNames.add(googleSheetsDividend.get종목());
              }
              return dividend;
            })
            .filter(Objects::nonNull)
            .toList();

    requireUsableImport(
        "dividend", existingCount, googleSheetsDividendList.size(), dividends.size());
    // 거래와 같다 - 읽고 쓸 만한지 본 뒤에 이 사용자 계좌의 배당만 지운다.
    accountService
        .findByUserId(userId)
        .forEach(a -> dividendRepository.deleteByAccountId(a.getId()));
    dividendRepository.saveAll(dividends);
    var result =
        new LedgerImportResult(
            googleSheetsDividendList.size(), dividends.size(), List.copyOf(unknownStockNames));
    logImport("dividend", result);
    return result;
  }

  /**
   * "배당주 검색" 시트에서 종목코드/보유 주식수/매수 평단가를 읽어, 월배당 기준(프로필)에 등록된 종목에 한해 사용자의 월배당 스냅샷(시뮬레이터 데이터)을 추가/갱신한다.
   * 배당 통계는 지급 이력에서 계산해 함께 반영하여 기존 통계가 0으로 덮이는 것을 방지한다.
   *
   * @return 추가/갱신한 스냅샷 건수
   */
  public int importMonthlyDividendSnapshotsFromGoogleSheet(UUID userId) {
    var rows = stockGoogleSheetService.getGoogleSheetDividendSearchList(userId);
    if (rows == null || rows.isEmpty()) {
      return 0;
    }

    // 월배당 기준(프로필)에 등록된 종목 ID 집합 — 이 종목들만 대상으로 한다.
    var profileStockItemIds =
        monthlyDividendProfileRepository.findAllByOrderByDisplayOrderAscUpdatedDateDesc().stream()
            .map(MonthlyDividendProfile::getStockItemId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    if (profileStockItemIds.isEmpty()) {
      return 0;
    }

    Instant now = Instant.now();
    int processed = 0;
    for (var row : rows) {
      String symbol = row.get종목코드() != null ? row.get종목코드().trim() : "";
      Integer heldQuantity = row.get보유_주식수();
      if (symbol.isEmpty() || heldQuantity == null || heldQuantity <= 0) {
        continue;
      }

      StockItem stockItem = stockItemRepository.findBySymbol(symbol);
      if (stockItem == null || !profileStockItemIds.contains(stockItem.getId())) {
        continue;
      }

      MonthlyDividendSnapshot snapshot =
          monthlyDividendSnapshotRepository
              .findByUserIdAndStockItemId(userId, stockItem.getId())
              .orElseGet(MonthlyDividendSnapshot::new);
      if (snapshot.getId() == null) {
        snapshot.setCreatedDate(now);
      }
      snapshot.setUserId(userId);
      snapshot.setStockItemId(stockItem.getId());
      snapshot.setHeldQuantity(heldQuantity);
      snapshot.setAverageBuyPrice(row.get매수_평단가() != null ? row.get매수_평단가() : BigDecimal.ZERO);

      // 배당 통계는 지급 이력에서 계산해 함께 반영(없으면 기존 값 보존).
      MonthlyDividendPayoutService.SnapshotStats stats =
          monthlyDividendPayoutService.computeSnapshotStats(stockItem.getId());
      if (stats != null) {
        monthlyDividendPayoutService.applyStats(snapshot, stats, userId);
      } else if (snapshot.getAsOfDate() == null) {
        snapshot.setAsOfDate(LocalDate.now(KST));
      }
      snapshot.setUpdatedDate(now);

      monthlyDividendSnapshotRepository.save(snapshot);
      processed++;
    }

    return processed;
  }

  private StockItem toStockItem(GoogleSheetStockItem googleSheetStockItem) {
    StockItem stockItem = new StockItem();
    stockItem.setMarket("KRX");
    stockItem.setSymbol(googleSheetStockItem.get종목코드());
    stockItem.setName(googleSheetStockItem.get종목이름());
    return stockItem;
  }

  /**
   * 시트의 태그 열로 태그를 다시 만든다.
   *
   * <p>analysis 태그는 시트가 아니라 분석 대상 추가(StockAnalysisService.addTargets)가 붙여 시트에 없다. 통째로 지우면 종목 갱신 한
   * 번에 분석 대상이 사라져 남긴다(사용자 요청 2026-11-27).
   */
  void syncStockItemTags(
      List<GoogleSheetStockItem> googleSheetStockItemList, List<StockItem> savedStockItemList) {
    var uniqueTagKeys = new LinkedHashSet<String>();
    var sheetTags = new ArrayList<StockItemTag>();
    for (var tag : stockItemTagRepository.findAll()) {
      if (StockAnalysisService.ANALYSIS_TAG.equals(tag.getTag())) {
        uniqueTagKeys.add(tag.getStockItemId() + "::" + tag.getTag());
      } else {
        sheetTags.add(tag);
      }
    }
    Map<String, StockItem> stockItemBySymbol =
        savedStockItemList.stream()
            .filter(stockItem -> StringUtils.hasText(stockItem.getSymbol()))
            .collect(
                Collectors.toMap(
                    stockItem -> stockItem.getSymbol().trim(),
                    stockItem -> stockItem,
                    (left, right) -> left,
                    LinkedHashMap::new));
    Map<String, StockItem> stockItemByName =
        savedStockItemList.stream()
            .filter(stockItem -> StringUtils.hasText(stockItem.getName()))
            .collect(
                Collectors.toMap(
                    stockItem -> stockItem.getName().trim(),
                    stockItem -> stockItem,
                    (left, right) -> left,
                    LinkedHashMap::new));

    List<StockItemTag> stockItemTags = new ArrayList<>();

    for (var googleSheetStockItem : googleSheetStockItemList) {
      StockItem stockItem =
          resolveStockItem(googleSheetStockItem, stockItemBySymbol, stockItemByName);
      if (stockItem == null) {
        continue;
      }

      for (var tagName : parseTags(googleSheetStockItem.get태그())) {
        String uniqueKey = stockItem.getId() + "::" + tagName;
        if (!uniqueTagKeys.add(uniqueKey)) {
          continue;
        }

        var stockItemTag = new StockItemTag();
        stockItemTag.setStockItemId(stockItem.getId());
        stockItemTag.setTag(tagName);
        stockItemTags.add(stockItemTag);
      }
    }

    // 지우기 전에 본다. 던지면 종목 저장까지 되돌아간다. 지울 태그가 없으면 잃을 것도 없다.
    if (!sheetTags.isEmpty()) {
      requireUsableImport(
          "stock item tag",
          sheetTags.size(),
          googleSheetStockItemList.size(),
          stockItemTags.size());
      stockItemTagRepository.deleteAll(sheetTags);
    }
    if (!stockItemTags.isEmpty()) {
      stockItemTagRepository.saveAll(stockItemTags);
    }

    log.debug("Synced {} stock item tags", stockItemTags.size());
  }

  private StockItem resolveStockItem(
      GoogleSheetStockItem googleSheetStockItem,
      Map<String, StockItem> stockItemBySymbol,
      Map<String, StockItem> stockItemByName) {
    if (googleSheetStockItem == null) {
      return null;
    }

    if (StringUtils.hasText(googleSheetStockItem.get종목코드())) {
      var stockItem = stockItemBySymbol.get(googleSheetStockItem.get종목코드().trim());
      if (stockItem != null) {
        return stockItem;
      }
    }

    if (StringUtils.hasText(googleSheetStockItem.get종목이름())) {
      return stockItemByName.get(googleSheetStockItem.get종목이름().trim());
    }

    return null;
  }

  private List<String> parseTags(String rawTags) {
    if (!StringUtils.hasText(rawTags)) {
      return List.of();
    }

    var tags = new LinkedHashSet<String>();
    for (var tag : rawTags.split(",")) {
      if (!StringUtils.hasText(tag)) {
        continue;
      }
      tags.add(tag.trim());
    }
    return new ArrayList<>(tags);
  }

  /**
   * 시트 구분 칸을 매매 종류로 읽는다. 매수 · 매도 말고는 null(그 행을 버린다).
   *
   * <p>예전엔 '매수' 와 정확히 같지 않으면 전부 매도로 담았다 - 뒤 공백 · 오타 · 빈칸 하나가 매수를 매도로 뒤집어 보유 수량과 실현 손익이 아무 표시 없이
   * 틀어졌다(2026-10-28 감사).
   */
  private static TradeType tradeType(String raw) {
    return switch (raw == null ? "" : raw.trim()) {
      case "매수" -> TradeType.BUY;
      case "매도" -> TradeType.SELL;
      default -> null;
    };
  }

  private Trade toTrade(
      GoogleSheetTrade googleSheetTrade,
      HashMap<String, UUID> accountMap,
      List<StockItem> stockItemList) {
    if (!hasTradePriceAndQuantity(googleSheetTrade)) {
      return null;
    }
    TradeType type = tradeType(googleSheetTrade.get구분());
    if (type == null) {
      log.warn("Skip trade row with unknown type: {}", googleSheetTrade.get구분());
      return null;
    }

    // 날짜도 NOT NULL 이다 - 빈 칸 · 못 읽은 날짜 한 행이 saveAll 전체를 막지 않게 그 행만 버린다.
    if (googleSheetTrade.get날짜() == null) {
      log.warn("Skip trade row without a readable date: stock={}", googleSheetTrade.get종목());
      return null;
    }

    Trade trade = new Trade();
    trade.setType(type);
    trade.setQuantity(googleSheetTrade.get매매_수량());
    trade.setPrice(googleSheetTrade.get매매가());
    trade.setFee(googleSheetTrade.get수수료() == null ? BigDecimal.ZERO : googleSheetTrade.get수수료());
    trade.setTax(googleSheetTrade.get거래세() == null ? BigDecimal.ZERO : googleSheetTrade.get거래세());
    trade.setTradeDate(googleSheetTrade.get날짜());
    trade.setRealizedProfit(googleSheetTrade.get매도_실현_손익());

    // 계좌는 NOT NULL 이다 - 빈 칸 · 모르는 계좌 행을 계좌 없이 담으면 saveAll 이 그 한 행 때문에 통째로 실패했다(2026-10-27 감사).
    // 배당 가져오기(toDividend)처럼 그 행만 버린다.
    String accountName = googleSheetTrade.get계좌();
    UUID accountId =
        accountName != null && !accountName.isBlank() ? accountMap.get(accountName.trim()) : null;
    if (accountId == null) {
      log.warn("Skip trade row without a known account: {}", accountName);
      return null;
    }
    trade.setAccountId(accountId);

    var stockItem =
        stockItemList.stream()
            .filter(s -> sameStockName(s.getName(), googleSheetTrade.get종목()))
            .findFirst()
            .orElse(null);

    if (stockItem == null) {
      log.debug("stockItem not found : {}", googleSheetTrade.get종목());
      return null;
    }

    trade.setStockItemId(stockItem.getId());
    return trade;
  }

  private boolean hasTradePriceAndQuantity(GoogleSheetTrade googleSheetTrade) {
    if (googleSheetTrade == null) {
      return false;
    }

    if (googleSheetTrade.get매매가() != null && googleSheetTrade.get매매_수량() != null) {
      return true;
    }

    log.debug(
        "Skipping trade row without price or quantity: date={}, stock={}, type={}, account={}",
        googleSheetTrade.get날짜(),
        googleSheetTrade.get종목(),
        googleSheetTrade.get구분(),
        googleSheetTrade.get계좌());
    return false;
  }

  private Map<String, UUID> prepareAccountMap(UUID userId, List<GoogleSheetDividend> records) {
    var accountMap =
        accountService.findByUserId(userId).stream()
            .collect(
                Collectors.toMap(
                    Account::getName, Account::getId, (left, right) -> left, LinkedHashMap::new));

    records.stream()
        .map(GoogleSheetDividend::get계좌)
        .filter(StringUtils::hasText)
        .map(String::trim)
        .forEach(accountName ->
            accountMap.computeIfAbsent(
                accountName,
                name -> {
                  var newAccount = new Account();
                  newAccount.setUserId(userId);
                  newAccount.setName(name);
                  var savedAccount = accountService.createAccount(newAccount);
                  log.debug("Created account for dividend import: {}", name);
                  return savedAccount.getId();
                }));

    return accountMap;
  }

  /**
   * 종목명 → id. 시트의 이름이 없는 종목이면 만들지 않는다 - 그 행은 toDividend 가 버리고 결과의 "모르는 이름" 에 남는다. 예전에는 DIV+난수 심볼 ·
   * KOSPI 종목을 새로 만들어 붙여, 오타 · 이름 변경 행이 "다 들어갔다" 로 보고되면서 매매와 따로 노는 가짜 종목에 쌓였다(2026-10-27 감사, 그때 그렇게
   * 만든 종목 0 개 확인).
   */
  private Map<String, UUID> prepareStockItemMap() {
    return StreamSupport.stream(stockItemRepository.findAll().spliterator(), false)
        .collect(
            Collectors.toMap(
                StockItem::getName, StockItem::getId, (left, right) -> left, LinkedHashMap::new));
  }

  private Dividend toDividend(
      GoogleSheetDividend googleSheetsDividend,
      Map<String, UUID> accountMap,
      Map<String, UUID> stockItemMap) {
    var accountName = googleSheetsDividend.get계좌();
    var stockName = googleSheetsDividend.get종목();

    if (!StringUtils.hasText(accountName) || !StringUtils.hasText(stockName)) {
      return null;
    }

    var accountId = accountMap.get(accountName.trim());
    var stockItemId = stockItemMap.get(stockName.trim());
    var payDate = parsePayDate(googleSheetsDividend.get지급일());

    if (accountId == null || stockItemId == null || payDate == null) {
      log.warn(
          "Skip dividend row. accountId: {}, stockItemId: {}, payDate: {}",
          accountId,
          stockItemId,
          payDate);
      return null;
    }

    // 주식 수가 비어 있는 행(구글 시트의 빈/요약 행 등)은 적재하지 않는다.
    if (googleSheetsDividend.get주식수() == null) {
      log.warn(
          "Skip dividend row with empty share count. account: {}, stock: {}, payDate: {}",
          accountName,
          stockName,
          payDate);
      return null;
    }

    var dividend = new Dividend();
    dividend.setAccountId(accountId);
    dividend.setStockItemId(stockItemId);
    dividend.setType("DIVIDEND");
    dividend.setQuantity(googleSheetsDividend.get주식수());
    dividend.setAmountPerShare(nz(googleSheetsDividend.get분배금액())); // 주당 분배금 (per-share)
    dividend.setTaxPerShare(nz(googleSheetsDividend.get주당과세표준액()));
    dividend.setGrossAmount(
        googleSheetsDividend.get배당금() == null
            ? BigDecimal.ZERO
            : googleSheetsDividend.get배당금()); // 총 배당금액 (= 분배금액 × 주식수)
    dividend.setTax(
        googleSheetsDividend.get세금() == null ? BigDecimal.ZERO : googleSheetsDividend.get세금());
    dividend.setFee(BigDecimal.ZERO);
    dividend.setTaxableAmount(googleSheetsDividend.get과세금액()); // 스프레드시트의 과세금액 직접 저장
    dividend.setRecordDate(payDate);
    dividend.setPayDate(payDate);
    return dividend;
  }

  private Instant parsePayDate(String value) {
    if (!StringUtils.hasText(value)) {
      return null;
    }
    var trimmed = value.trim();
    for (var formatter : DATE_FORMATTERS) {
      try {
        // 한국 시간 기준 15:00 저장 (UTC +9) -> 00:00 저장 이슈 (전일 15:00)
        // 한국 시장 개장 시간인 09:00 기준으로 저장하여 UTC 00:00 으로 맞춤
        return LocalDate.parse(trimmed, formatter).atTime(9, 0).atZone(KST).toInstant();
      } catch (DateTimeParseException ignored) {
        // try next pattern
      }
    }
    log.warn("Unable to parse dividend pay date: {}", value);
    return null;
  }
}
