package net.luversof.api.bookkeeping.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.luversof.boot.exception.BlueskyException;
import io.github.luversof.boot.uuid.UuidGenerator;
import net.luversof.api.bookkeeping.constant.BookkeepingErrorCode;
import net.luversof.api.bookkeeping.domain.Asset;
import net.luversof.api.bookkeeping.domain.Category;
import net.luversof.api.bookkeeping.domain.Entry;
import net.luversof.api.bookkeeping.repository.AssetRepository;
import net.luversof.api.bookkeeping.repository.CategoryRepository;
import net.luversof.api.bookkeeping.repository.EntryQuery;
import net.luversof.api.bookkeeping.repository.EntryRepository;
import net.luversof.api.bookkeeping.repository.RecurringDoneRepository;

/** 내역 검색 · 추가 · 수정 · 삭제. MEMBER 이상. 검증 규칙은 {@link EntryRules}. */
@Service
public class EntryService {

  // shortcut: 한 번에 최대 2000건, 화면이 페이지를 넘기게 되면 그때 페이지 단위로 바꾼다.
  static final int SEARCH_LIMIT = 2000;

  /** 자동완성 후보 수. */
  static final int SUGGEST_LIMIT = 10;

  /** 자동완성은 두 글자부터. */
  static final int SUGGEST_MIN_LENGTH = 2;

  /**
   * 검색 조건. 기간은 양 끝 포함이고 null 이면 그쪽 끝이 없다(둘 다 null = 전체 기간). 나머지는 null · 비면 조건 없음. 분류끼리 · 자산끼리는
   * "또는", 서로 다른 조건은 "그리고".
   */
  public record EntrySearch(
      LocalDate from, LocalDate to, String q, List<UUID> categoryIds, List<UUID> assetIds) {}

  private final EntryRepository entryRepository;
  private final EntryQuery entryQuery;
  private final AssetRepository assetRepository;
  private final CategoryRepository categoryRepository;
  private final CategoryService categoryService;
  private final RecurringDoneRepository recurringDoneRepository;
  private final JdbcAggregateOperations jdbcAggregateOperations;
  private final UuidGenerator uuidGenerator;
  private final BookAccess bookAccess;
  private final MessageSource messageSource;

  public EntryService(
      EntryRepository entryRepository,
      EntryQuery entryQuery,
      AssetRepository assetRepository,
      CategoryRepository categoryRepository,
      CategoryService categoryService,
      RecurringDoneRepository recurringDoneRepository,
      JdbcAggregateOperations jdbcAggregateOperations,
      UuidGenerator uuidGenerator,
      BookAccess bookAccess,
      MessageSource messageSource) {
    this.entryRepository = entryRepository;
    this.entryQuery = entryQuery;
    this.assetRepository = assetRepository;
    this.categoryRepository = categoryRepository;
    this.categoryService = categoryService;
    this.recurringDoneRepository = recurringDoneRepository;
    this.jdbcAggregateOperations = jdbcAggregateOperations;
    this.uuidGenerator = uuidGenerator;
    this.bookAccess = bookAccess;
    this.messageSource = messageSource;
  }

  public List<Entry> search(UUID bookId, UUID userId, EntrySearch s) {
    bookAccess.requireMember(bookId, userId);
    if (s.from() != null && s.to() != null && s.from().isAfter(s.to())) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
    var categoryIds =
        isEmpty(s.categoryIds())
            ? null
            : s.categoryIds().stream()
                .flatMap(id -> categoryService.selfAndChildIds(bookId, id).stream())
                .distinct()
                .toList();
    var assetIds = isEmpty(s.assetIds()) ? null : s.assetIds();
    return entryQuery.search(bookId, s.from(), s.to(), s.q(), categoryIds, assetIds, SEARCH_LIMIT);
  }

  /** 검색 자동완성 후보: q(두 글자부터)가 들어간 내용 · 메모를 많이 쓴 순으로 최대 10개. */
  public List<String> suggest(UUID bookId, UUID userId, String q) {
    bookAccess.requireMember(bookId, userId);
    if (q == null || q.strip().length() < SUGGEST_MIN_LENGTH) {
      return List.of();
    }
    return entryQuery.suggest(bookId, q, SUGGEST_LIMIT);
  }

  /** 가장 이른 내역 날짜(월 이동의 연도 목록 시작). 내역이 없으면 null. */
  public LocalDate firstDate(UUID bookId, UUID userId) {
    bookAccess.requireMember(bookId, userId);
    return entryQuery.firstDate(bookId);
  }

  /** 오늘까지의 내역 중 가장 늦은 날짜(통계가 여기까지만 "지출 없음"으로 센다). 내역이 없으면 null. */
  public LocalDate lastDate(UUID bookId, UUID userId) {
    bookAccess.requireMember(bookId, userId);
    return entryQuery.lastDate(bookId, LocalDate.now());
  }

  private static boolean isEmpty(List<?> list) {
    return list == null || list.isEmpty();
  }

  @Transactional(transactionManager = "bookkeepingTransactionManager")
  public Entry create(UUID bookId, UUID userId, EntryCommand command) {
    bookAccess.requireMember(bookId, userId);
    return jdbcAggregateOperations.insert(
        toEntry(bookId, uuidGenerator.create(), command, userId, Timestamps.now()));
  }

  /**
   * 한꺼번에 넣기(CSV 가져오기). 최대 2000 건, 하나라도 틀리면 아무것도 넣지 않는다 - IMPORT_ROW_INVALID 에 몇 번째(1 부터)와 그 줄의 사유를
   * 싣는다.
   */
  @Transactional(transactionManager = "bookkeepingTransactionManager")
  public int importAll(UUID bookId, UUID userId, List<EntryCommand> commands) {
    bookAccess.requireMember(bookId, userId);
    if (commands == null || commands.isEmpty() || commands.size() > SEARCH_LIMIT) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
    var now = Timestamps.now();
    for (int i = 0; i < commands.size(); i++) {
      Entry entry;
      try {
        entry = toEntry(bookId, uuidGenerator.create(), commands.get(i), userId, now);
      } catch (BlueskyException e) {
        throw BookkeepingErrorCode.IMPORT_ROW_INVALID.exception(i + 1, reason(e));
      }
      jdbcAggregateOperations.insert(entry);
    }
    return commands.size();
  }

  /** 여러 내역의 분류만 한 번에 바꾼다(최대 2000 건). 하나라도 없거나 종류가 분류와 다르면 아무것도 바꾸지 않는다. */
  @Transactional(transactionManager = "bookkeepingTransactionManager")
  public int changeCategory(UUID bookId, UUID userId, List<UUID> entryIds, UUID categoryId) {
    bookAccess.requireMember(bookId, userId);
    if (isEmpty(entryIds) || entryIds.size() > SEARCH_LIMIT) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
    var category = category(bookId, categoryId);
    if (category == null) {
      throw BookkeepingErrorCode.NOT_EXIST_CATEGORY.exception();
    }
    var ids = Set.copyOf(entryIds);
    var changed = new ArrayList<Entry>();
    for (var e : entryRepository.findAllById(ids)) {
      if (!e.bookId().equals(bookId)) {
        throw BookkeepingErrorCode.NOT_EXIST_ENTRY.exception();
      }
      if (e.type().categoryKind() != category.kind()) {
        throw BookkeepingErrorCode.CATEGORY_KIND_MISMATCH.exception();
      }
      changed.add(e.withCategoryId(categoryId));
    }
    if (changed.size() != ids.size()) {
      throw BookkeepingErrorCode.NOT_EXIST_ENTRY.exception();
    }
    entryRepository.saveAll(changed);
    return changed.size();
  }

  /** 기록자 · 기록 시각은 처음 값을 유지한다. */
  @Transactional(transactionManager = "bookkeepingTransactionManager")
  public Entry update(UUID bookId, UUID userId, UUID entryId, EntryCommand command) {
    bookAccess.requireMember(bookId, userId);
    var entry = find(bookId, entryId);
    return entryRepository.save(
        toEntry(bookId, entry.id(), command, entry.createdBy(), entry.createdDate()));
  }

  @Transactional(transactionManager = "bookkeepingTransactionManager")
  public void delete(UUID bookId, UUID userId, UUID entryId) {
    bookAccess.requireMember(bookId, userId);
    var entry = find(bookId, entryId);
    recurringDoneRepository.deleteByEntryId(entry.id()); // 반복 회차였으면 다시 도래한다
    entryRepository.delete(entry);
  }

  private Entry toEntry(UUID bookId, UUID id, EntryCommand c, UUID createdBy, Instant createdDate) {
    var toAmount =
        EntryRules.check(
            c,
            asset(bookId, c.assetId()),
            asset(bookId, c.toAssetId()),
            category(bookId, c.categoryId()));
    return new Entry(
        id,
        bookId,
        c.type(),
        c.entryDate(),
        c.entryTime(),
        c.amount(),
        toAmount,
        c.assetId(),
        c.toAssetId(),
        c.categoryId(),
        blankToNull(c.content()),
        blankToNull(c.memo()),
        c.installmentMonths(),
        createdBy,
        createdDate);
  }

  private String reason(BlueskyException e) {
    return messageSource.getMessage(
        "BlueskyException." + e.getErrorCode(),
        e.getErrorMessageArgs(),
        e.getErrorCode(),
        LocaleContextHolder.getLocale());
  }

  private Entry find(UUID bookId, UUID entryId) {
    return entryRepository
        .findById(entryId)
        .filter(e -> e.bookId().equals(bookId))
        .orElseThrow(BookkeepingErrorCode.NOT_EXIST_ENTRY::exception);
  }

  /** 다른 가계부의 자산은 없는 것으로 본다. */
  private Asset asset(UUID bookId, UUID assetId) {
    return assetId == null
        ? null
        : assetRepository.findById(assetId).filter(a -> a.bookId().equals(bookId)).orElse(null);
  }

  private Category category(UUID bookId, UUID categoryId) {
    return categoryId == null
        ? null
        : categoryRepository
            .findById(categoryId)
            .filter(c -> c.bookId().equals(bookId))
            .orElse(null);
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }
}
