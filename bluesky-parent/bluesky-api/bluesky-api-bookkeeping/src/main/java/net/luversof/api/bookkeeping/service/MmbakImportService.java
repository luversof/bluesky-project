package net.luversof.api.bookkeeping.service;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataAccessException;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.luversof.boot.exception.BlueskyException;
import io.github.luversof.boot.uuid.UuidGenerator;
import net.luversof.api.bookkeeping.constant.AssetKind;
import net.luversof.api.bookkeeping.constant.BookkeepingErrorCode;
import net.luversof.api.bookkeeping.constant.EntryType;
import net.luversof.api.bookkeeping.domain.Asset;
import net.luversof.api.bookkeeping.domain.Book;
import net.luversof.api.bookkeeping.domain.Category;
import net.luversof.api.bookkeeping.domain.Entry;
import net.luversof.api.bookkeeping.repository.AssetRepository;
import net.luversof.api.bookkeeping.repository.CategoryRepository;
import net.luversof.api.bookkeeping.repository.ExternalIdQuery;
import net.luversof.api.bookkeeping.repository.ExternalIdQuery.ImportedEntry;
import net.luversof.api.bookkeeping.repository.ExternalIdQuery.Table;
import net.luversof.api.bookkeeping.repository.MmbakSyncQuery;
import net.luversof.api.bookkeeping.repository.MmbakSyncQuery.MmbakSync;

/**
 * 편한가계부 백업(.mmbak) 동기화. OWNER 만. 규칙은 docs/design/bookkeeping-mmbak-sync.md.
 *
 * <p>원본 ID(externalId)로 짝지어 원본이 이긴다. 직접 넣은 행(externalId 없음)은 바꾸지 않는다. 파일 하나가 트랜잭션 하나다.
 */
@Service
public class MmbakImportService {

  /** 개수. 자산 · 분류는 deleted 대신 hidden, 내역은 linked · hidden 이 늘 0 이다. */
  public record Counts(
      int created, int linked, int updated, int hidden, int deleted, int unchanged) {}

  /**
   * 기준일이 바뀌었을 때만 monthStartDay(전 → 후), 아니면 null. changes 는 삭제 → 바뀜 → 추가 순.
   *
   * <p>sourceLastDate: 백업에서 오늘까지 든 마지막 내역의 날. 옛 백업을 올렸는지 가릴 때 쓴다.
   */
  public record MmbakImportResult(
      boolean dryRun,
      Counts assets,
      Counts categories,
      Counts entries,
      DayChange monthStartDay,
      List<EntryChange> changes,
      LocalDate sourceLastDate) {}

  /** 내역 하나의 변화. 추가면 before, 삭제면 after 가 null. */
  public record EntryChange(EntryLine before, EntryLine after) {}

  /** 이름을 붙인 내역 한 줄. */
  public record EntryLine(
      EntryType type,
      LocalDate entryDate,
      LocalTime entryTime,
      BigDecimal amount,
      BigDecimal toAmount,
      String asset,
      String toAsset,
      String category,
      String content,
      String memo,
      Integer installmentMonths) {}

  /** 추가를 돌려주는 최대 줄 수. 전체 개수는 Counts 에 있다. */
  static final int CREATED_LIMIT = 50;

  private static final int HISTORY_LIMIT = 10;

  private static final Logger log = LoggerFactory.getLogger(MmbakImportService.class);

  /** 삭제 · 바뀜을 돌려주는 최대 줄 수. 반영 전에 잃는 것을 모두 볼 수 있게 넉넉히 둔다. */
  static final int CHANGE_LIMIT = 2000;

  public record DayChange(int from, int to) {}

  public record SyncStatus(boolean synced) {}

  private static final String CURRENCY =
      "KRW"; // shortcut: 원본이 원화뿐이라 고정, 외화 자산이 생기면 ZCURRENCYUID 를 읽는다

  private final AssetRepository assetRepository;
  private final CategoryRepository categoryRepository;
  private final ExternalIdQuery externalIdQuery;
  private final JdbcAggregateOperations jdbcAggregateOperations;
  private final UuidGenerator uuidGenerator;
  private final MmbakSyncQuery mmbakSyncQuery;
  private final BookAccess bookAccess;
  private final MessageSource messageSource;
  private final TransactionTemplate transactionTemplate;

  public MmbakImportService(
      AssetRepository assetRepository,
      CategoryRepository categoryRepository,
      ExternalIdQuery externalIdQuery,
      JdbcAggregateOperations jdbcAggregateOperations,
      UuidGenerator uuidGenerator,
      MmbakSyncQuery mmbakSyncQuery,
      BookAccess bookAccess,
      MessageSource messageSource,
      @Qualifier("bookkeepingTransactionManager") PlatformTransactionManager transactionManager) {
    this.assetRepository = assetRepository;
    this.categoryRepository = categoryRepository;
    this.externalIdQuery = externalIdQuery;
    this.jdbcAggregateOperations = jdbcAggregateOperations;
    this.uuidGenerator = uuidGenerator;
    this.mmbakSyncQuery = mmbakSyncQuery;
    this.bookAccess = bookAccess;
    this.messageSource = messageSource;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  /** 동기화한 적이 있나: 가져온 행을 화면에서 고치면 다음 동기화가 되돌린다고 알릴 때 쓴다. */
  public SyncStatus status(UUID bookId, UUID userId) {
    bookAccess.requireMember(bookId, userId);
    return new SyncStatus(externalIdQuery.hasImportedEntries(bookId));
  }

  /** dryRun 이면 같은 계산을 하고 롤백한다. 올린 파일은 트랜잭션 밖에서 읽는다 - 읽기가 오래 걸려도 DB 연결을 잡지 않는다. */
  public MmbakImportResult importFile(UUID bookId, UUID userId, Path file, boolean dryRun) {
    bookAccess.requireOwner(bookId, userId);
    var data = Mmbak.read(file);
    var result =
        transactionTemplate.execute(status -> {
          var synced = sync(bookId, userId, data, dryRun);
          if (dryRun) {
            status.setRollbackOnly();
          }
          return synced;
        });
    if (!dryRun) {
      record(bookId, result);
    }
    return result;
  }

  /** 이력을 남긴다. 반영이 끝난 뒤라 이력을 못 남겨도 동기화는 성공이다(표를 아직 만들지 않은 PC 포함). */
  private void record(UUID bookId, MmbakImportResult result) {
    var entries = result.entries();
    try {
      mmbakSyncQuery.insert(
          bookId, result.sourceLastDate(), entries.created(), entries.updated(), entries.deleted());
    } catch (DataAccessException e) {
      log.warn("mmbak sync history not saved: {}", bookId, e);
    }
  }

  /** 최근 동기화 이력 {@value #HISTORY_LIMIT}번. */
  public List<MmbakSync> history(UUID bookId, UUID userId) {
    bookAccess.requireMember(bookId, userId);
    return mmbakSyncQuery.latest(bookId, HISTORY_LIMIT);
  }

  private MmbakImportResult sync(UUID bookId, UUID userId, Mmbak.Data data, boolean dryRun) {
    var assetCounts = new Tally();
    var assets = syncAssets(bookId, data.assets(), assetCounts);
    var categoryCounts = new Tally();
    var categories = syncCategories(bookId, data, categoryCounts);
    var entryCounts = new Tally();
    var changes = syncEntries(bookId, userId, data.entries(), assets, categories, entryCounts);
    var dayChange = syncMonthStartDay(bookId, data.monthStartDay());

    return new MmbakImportResult(
        dryRun,
        assetCounts.counts(),
        categoryCounts.counts(),
        entryCounts.counts(),
        dayChange,
        changes,
        data.entries().stream()
            .map(Mmbak.SourceEntry::entryDate)
            .filter(d -> !d.isAfter(LocalDate.now()))
            .max(java.util.Comparator.naturalOrder())
            .orElse(null));
  }

  /** 기준일도 원본이 이긴다(2026-12-06 사용자). 원본에 없으면 그대로 둔다. */
  private DayChange syncMonthStartDay(UUID bookId, Integer source) {
    var book = jdbcAggregateOperations.findById(bookId, Book.class);
    if (source == null || book == null || book.monthStartDay() == source) {
      return null;
    }
    jdbcAggregateOperations.update(
        new Book(book.id(), book.name(), book.baseCurrency(), source, book.createdDate()));
    return new DayChange(book.monthStartDay(), source);
  }

  // ---- 자산

  /** 원본 ID → 저장된 자산. */
  private Map<String, Asset> syncAssets(UUID bookId, List<Mmbak.SourceAsset> sources, Tally tally) {
    var existing = assetRepository.findByBookIdOrderByDisplayOrder(bookId);
    var externalIds = externalIdQuery.externalIds(Table.ASSET, bookId);
    var byExternalId = index(existing, externalIds, Asset::id);
    var linkable =
        new ArrayList<>(existing.stream().filter(a -> !externalIds.containsKey(a.id())).toList());

    var result = new HashMap<String, Asset>();
    var unchanged = new HashSet<String>();
    // 체크카드의 연결 계좌. 앞에서 처리한 자산이나 이미 가져온 자산에서 찾고, 아직 없으면(원본 순서상 계좌가 뒤) 끝에서 다시 잇는다
    Function<Mmbak.SourceAsset, UUID> linkedId =
        s -> {
          if (s.linkedExternalId() == null) {
            return null;
          }
          var linked =
              result.getOrDefault(s.linkedExternalId(), byExternalId.get(s.linkedExternalId()));
          return linked != null && linked.kind() == AssetKind.BANK ? linked.id() : null;
        };
    for (var s : sources) {
      var current = byExternalId.get(s.externalId());
      if (current == null) {
        // 가져오는 금액은 늘 CURRENCY 다 - 이름이 같아도 외화 자산에는 잇지 않는다
        current =
            takeSameName(linkable, a -> a.name().equals(s.name()) && a.currency().equals(CURRENCY));
        if (current != null) {
          externalIdQuery.setExternalId(Table.ASSET, current.id(), s.externalId());
          tally.linked++;
        }
      }
      if (current == null) {
        var created =
            jdbcAggregateOperations.insert(
                toAsset(uuidGenerator.create(), bookId, CURRENCY, s, linkedId.apply(s)));
        externalIdQuery.setExternalId(Table.ASSET, created.id(), s.externalId());
        tally.created++;
        result.put(s.externalId(), created);
        continue;
      }
      var wanted = toAsset(current.id(), bookId, current.currency(), s, linkedId.apply(s));
      if (sameAsset(current, wanted)) {
        if (byExternalId.containsKey(s.externalId())) {
          tally.unchanged++;
          unchanged.add(s.externalId());
        }
        result.put(s.externalId(), current);
      } else {
        result.put(s.externalId(), assetRepository.save(wanted));
        if (byExternalId.containsKey(s.externalId())) {
          tally.updated++;
        }
      }
    }
    for (var s : sources) {
      var asset = result.get(s.externalId());
      var linked = linkedId.apply(s);
      if (!Objects.equals(asset.linkedAssetId(), linked)) {
        result.put(s.externalId(), assetRepository.save(withLinked(asset, linked)));
        if (unchanged.remove(s.externalId())) {
          tally.unchanged--;
          tally.updated++;
        }
      }
    }
    hideMissing(
        byExternalId, result.keySet(), Asset::hidden, a -> assetRepository.save(hidden(a)), tally);
    return result;
  }

  private static Asset toAsset(
      UUID id, UUID bookId, String currency, Mmbak.SourceAsset s, UUID linkedAssetId) {
    return new Asset(
        id,
        bookId,
        s.kind(),
        s.name(),
        currency,
        s.openingBalance(),
        s.paymentDay(),
        linkedAssetId,
        s.displayOrder(),
        s.hidden());
  }

  private static Asset withLinked(Asset a, UUID linkedAssetId) {
    return new Asset(
        a.id(),
        a.bookId(),
        a.kind(),
        a.name(),
        a.currency(),
        a.openingBalance(),
        a.paymentDay(),
        linkedAssetId,
        a.displayOrder(),
        a.hidden());
  }

  private static boolean sameAsset(Asset a, Asset b) {
    return a.kind() == b.kind()
        && a.name().equals(b.name())
        && a.openingBalance().compareTo(b.openingBalance()) == 0
        && Objects.equals(a.paymentDay(), b.paymentDay())
        && Objects.equals(a.linkedAssetId(), b.linkedAssetId())
        && a.displayOrder() == b.displayOrder()
        && a.hidden() == b.hidden();
  }

  private static Asset hidden(Asset a) {
    return new Asset(
        a.id(),
        a.bookId(),
        a.kind(),
        a.name(),
        a.currency(),
        a.openingBalance(),
        a.paymentDay(),
        a.linkedAssetId(),
        a.displayOrder(),
        true);
  }

  // ---- 분류

  private Map<String, Category> syncCategories(UUID bookId, Mmbak.Data data, Tally tally) {
    var sources = data.categories();
    var used =
        data.entries().stream().map(Mmbak.SourceEntry::categoryId).collect(Collectors.toSet());
    var existing = categoryRepository.findByBookIdOrderByDisplayOrder(bookId);
    var externalIds = externalIdQuery.externalIds(Table.CATEGORY, bookId);
    var byExternalId = index(existing, externalIds, Category::id);
    var linkable =
        new ArrayList<>(existing.stream().filter(c -> !externalIds.containsKey(c.id())).toList());

    var result = new HashMap<String, Category>();
    for (var s : sources) {
      var current = byExternalId.get(s.externalId());
      if (current == null) {
        current = takeSameName(linkable, c -> c.kind() == s.kind() && c.name().equals(s.name()));
        if (current != null) {
          externalIdQuery.setExternalId(Table.CATEGORY, current.id(), s.externalId());
          tally.linked++;
        }
      }
      if (current == null) {
        var created =
            jdbcAggregateOperations.insert(
                new Category(
                    uuidGenerator.create(),
                    bookId,
                    null,
                    s.kind(),
                    s.name(),
                    s.displayOrder(),
                    false,
                    false));
        externalIdQuery.setExternalId(Table.CATEGORY, created.id(), s.externalId());
        tally.created++;
        result.put(s.externalId(), created);
        continue;
      }
      // 연결한 기존 분류의 대 · 소 위치(parentId)는 그대로 둔다. 원본에 숨김이 없으니, 숨긴 분류는 원본 내역이 쓸 때만 다시 보인다
      var wanted =
          new Category(
              current.id(),
              bookId,
              current.parentId(),
              s.kind(),
              s.name(),
              s.displayOrder(),
              current.hidden() && !used.contains(s.externalId()),
              current.statsExcluded());
      if (wanted.equals(current)) {
        if (byExternalId.containsKey(s.externalId())) {
          tally.unchanged++;
        }
        result.put(s.externalId(), current);
      } else {
        result.put(s.externalId(), categoryRepository.save(wanted));
        if (byExternalId.containsKey(s.externalId())) {
          tally.updated++;
        }
      }
    }
    hideMissing(
        byExternalId,
        result.keySet(),
        Category::hidden,
        c ->
            categoryRepository.save(
                new Category(
                    c.id(),
                    c.bookId(),
                    c.parentId(),
                    c.kind(),
                    c.name(),
                    c.displayOrder(),
                    true,
                    c.statsExcluded())),
        tally);
    return result;
  }

  // ---- 내역

  private List<EntryChange> syncEntries(
      UUID bookId,
      UUID userId,
      List<Mmbak.SourceEntry> sources,
      Map<String, Asset> assets,
      Map<String, Category> categories,
      Tally tally) {
    var existing =
        externalIdQuery.importedEntries(bookId).stream()
            .collect(Collectors.toMap(ImportedEntry::externalId, ImportedEntry::entry));
    var now = Timestamps.now();
    var inserts = new ArrayList<ImportedEntry>();
    var updates = new ArrayList<Entry>();
    var seen = new HashSet<String>();

    for (var s : sources) {
      seen.add(s.externalId());
      var asset = assets.get(s.assetId());
      var toAsset = s.toAssetId() == null ? null : assets.get(s.toAssetId());
      var category = s.categoryId() == null ? null : categories.get(s.categoryId());
      var command =
          new EntryCommand(
              s.type(),
              s.entryDate(),
              s.entryTime(),
              s.amount(),
              null,
              asset == null ? null : asset.id(),
              toAsset == null ? null : toAsset.id(),
              category == null ? null : category.id(),
              s.content(),
              s.memo(),
              null);
      BigDecimal toAmount;
      try {
        toAmount = EntryRules.check(command, asset, toAsset, category);
      } catch (BlueskyException e) {
        throw BookkeepingErrorCode.MMBAK_ROW_INVALID.exception(s.externalId(), reason(e));
      }

      var current = existing.get(s.externalId());
      var entry =
          new Entry(
              current == null ? uuidGenerator.create() : current.id(),
              bookId,
              command.type(),
              command.entryDate(),
              command.entryTime(),
              command.amount(),
              toAmount,
              command.assetId(),
              command.toAssetId(),
              command.categoryId(),
              command.content(),
              command.memo(),
              null,
              current == null ? userId : current.createdBy(),
              current == null ? now : current.createdDate());
      if (current == null) {
        inserts.add(new ImportedEntry(s.externalId(), entry));
      } else if (sameEntry(current, entry)) {
        tally.unchanged++;
      } else {
        updates.add(entry);
      }
    }

    var deletes =
        existing.entrySet().stream()
            .filter(e -> !seen.contains(e.getKey()))
            .map(Map.Entry::getValue)
            .toList();
    externalIdQuery.deleteEntries(bookId, deletes.stream().map(Entry::id).toList());
    externalIdQuery.updateEntries(updates);
    externalIdQuery.insertEntries(inserts);
    tally.created += inserts.size();
    tally.updated += updates.size();
    tally.deleted += deletes.size();

    var lines = new LineNames(bookId);
    var byId = existing.values().stream().collect(Collectors.toMap(Entry::id, Function.identity()));
    return Stream.of(
            latest(deletes, CHANGE_LIMIT).map(e -> new EntryChange(lines.of(e), null)),
            latest(updates, CHANGE_LIMIT)
                .map(e -> new EntryChange(lines.of(byId.get(e.id())), lines.of(e))),
            latest(inserts.stream().map(ImportedEntry::entry).toList(), CREATED_LIMIT)
                .map(e -> new EntryChange(null, lines.of(e))))
        .flatMap(Function.identity())
        .toList();
  }

  private static Stream<Entry> latest(List<Entry> entries, int limit) {
    return entries.stream().sorted(Comparator.comparing(Entry::entryDate).reversed()).limit(limit);
  }

  /** 내역의 자산 · 분류 id 를 이름으로 바꾼다. */
  private final class LineNames {
    private final Map<UUID, String> assets;
    private final Map<UUID, String> categories;

    LineNames(UUID bookId) {
      assets =
          assetRepository.findByBookIdOrderByDisplayOrder(bookId).stream()
              .collect(Collectors.toMap(Asset::id, Asset::name));
      categories =
          categoryRepository.findByBookIdOrderByDisplayOrder(bookId).stream()
              .collect(Collectors.toMap(Category::id, Category::name));
    }

    EntryLine of(Entry e) {
      return new EntryLine(
          e.type(),
          e.entryDate(),
          e.entryTime(),
          e.amount(),
          e.toAmount(),
          assets.get(e.assetId()),
          assets.get(e.toAssetId()),
          categories.get(e.categoryId()),
          e.content(),
          e.memo(),
          e.installmentMonths());
    }
  }

  /** id · 기록자 · 기록 시각을 뺀 내용이 같은지. 금액은 자릿수(scale)를 무시한다. */
  static boolean sameEntry(Entry a, Entry b) {
    return a.type() == b.type()
        && a.entryDate().equals(b.entryDate())
        && Objects.equals(a.entryTime(), b.entryTime())
        && a.amount().compareTo(b.amount()) == 0
        && sameAmount(a.toAmount(), b.toAmount())
        && a.assetId().equals(b.assetId())
        && Objects.equals(a.toAssetId(), b.toAssetId())
        && Objects.equals(a.categoryId(), b.categoryId())
        && Objects.equals(a.content(), b.content())
        && Objects.equals(a.memo(), b.memo())
        && Objects.equals(a.installmentMonths(), b.installmentMonths());
  }

  private static boolean sameAmount(BigDecimal a, BigDecimal b) {
    return a == null ? b == null : b != null && a.compareTo(b) == 0;
  }

  // ---- 공통

  /** 원본 ID → 기존 행. */
  private static <T> Map<String, T> index(
      List<T> rows, Map<UUID, String> externalIds, Function<T, UUID> id) {
    var result = new HashMap<String, T>();
    for (var row : rows) {
      var externalId = externalIds.get(id.apply(row));
      if (externalId != null) {
        result.put(externalId, row);
      }
    }
    return result;
  }

  /** 조건에 맞는 연결 후보가 하나뿐이면 꺼내 돌려준다. 없거나 여럿이면 null(새로 만든다). */
  private static <T> T takeSameName(List<T> linkable, Predicate<T> sameName) {
    var matches = linkable.stream().filter(sameName).toList();
    if (matches.size() != 1) {
      return null;
    }
    linkable.remove(matches.get(0));
    return matches.get(0);
  }

  /** 원본에서 사라진 가져온 행을 숨긴다. 내역이 참조할 수 있어 지우지 않는다. */
  private static <T> void hideMissing(
      Map<String, T> byExternalId,
      Set<String> kept,
      Predicate<T> isHidden,
      Consumer<T> hide,
      Tally tally) {
    byExternalId.forEach((externalId, row) -> {
      if (!kept.contains(externalId) && !isHidden.test(row)) {
        hide.accept(row);
        tally.hidden++;
      }
    });
  }

  private String reason(BlueskyException e) {
    return messageSource.getMessage(
        "BlueskyException." + e.getErrorCode(),
        e.getErrorMessageArgs(),
        e.getErrorCode(),
        LocaleContextHolder.getLocale());
  }

  private static final class Tally {
    int created;
    int linked;
    int updated;
    int hidden;
    int deleted;
    int unchanged;

    Counts counts() {
      return new Counts(created, linked, updated, hidden, deleted, unchanged);
    }
  }
}
