package net.luversof.web.dynamiccrud2.admin.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapter;
import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver;
import net.luversof.web.dynamiccrud2.adapter.ReadAnalysis.ResultColumn;
import net.luversof.web.dynamiccrud2.adapter.TableMeta;
import net.luversof.web.dynamiccrud2.adapter.TableRef;
import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.DbTable;
import net.luversof.web.dynamiccrud2.domain.InputType;
import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.domain.QueryKind;
import net.luversof.web.dynamiccrud2.domain.SearchOperator;
import net.luversof.web.dynamiccrud2.domain.SearchSettings;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Action;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Target;
import net.luversof.web.dynamiccrud2.repository.MenuRepository;

/**
 * 메뉴 검색 설정: 조회 결과의 실제 컬럼 중에서 검색칸 · 통합 검색 컬럼을 고른다. 계산 결과처럼 원래 컬럼이 없는 값은 고를 수 없다(WHERE 에 그 식을 붙일 수
 * 없다).
 */
@Service
public class SearchService {

  private final MenuRepository menuRepository;
  private final FieldService fieldService;
  private final DatabaseAdapterResolver resolver;
  private final SettingLogService settingLog;

  public SearchService(
      MenuRepository menuRepository,
      FieldService fieldService,
      DatabaseAdapterResolver resolver,
      SettingLogService settingLog) {
    this.menuRepository = menuRepository;
    this.fieldService = fieldService;
    this.resolver = resolver;
    this.settingLog = settingLog;
  }

  /**
   * 고를 수 있는 컬럼 하나(설정 화면 한 줄).
   *
   * @param label 조회 결과 이름
   * @param header 화면 제목
   * @param operators 쓸 수 있는 비교 방식(첫 번째가 기본)
   * @param searchOn 검색칸으로 고름
   * @param operator 고른 방식(안 골랐으면 기본)
   * @param keywordAllowed 통합 검색에 넣을 수 있는 글자 컬럼
   * @param keywordOn 통합 검색에 넣음
   * @param indexUse 방식마다 인덱스를 쓰는지와 그 까닭(화면이 고른 방식의 것을 보인다)
   * @param hasValueList 필드에 값 목록이 있어 "값 목록" 셀렉트를 고를 수 있다
   * @param pick 검색칸을 무엇으로 채우나(저장값, 없으면 값 목록이 있을 때 LIST · 없을 때 INPUT)
   * @param values 검색용 값 목록(pick CUSTOM 의 "저장값=표시" 줄들)
   * @param required 이 칸을 채워야 목록을 보인다
   */
  public record Candidate(
      String label,
      String header,
      InputType inputType,
      List<SearchOperator> operators,
      boolean searchOn,
      SearchOperator operator,
      boolean keywordAllowed,
      boolean keywordOn,
      Map<SearchOperator, IndexUse> indexUse,
      boolean hasValueList,
      SearchSettings.Pick pick,
      String values,
      boolean required) {}

  /** 검색칸 하나의 저장 입력(화면 값 - 서비스가 고를 수 있는지 다시 본다) */
  public record FieldInput(
      SearchOperator operator, SearchSettings.Pick pick, String values, boolean required) {}

  /** 검색 방식 하나가 인덱스를 쓰는지(ok)와 화면 문구. known=false: 테이블 정보를 못 읽어 모른다(경고하지 않는다) */
  public record IndexUse(boolean ok, String text, boolean known) {

    public IndexUse(boolean ok, String text) {
      this(ok, text, true);
    }
  }

  /**
   * 인덱스 표 하나(메뉴 테이블 + 조회가 조인한 테이블).
   *
   * @param title 스키마.테이블
   * @param indexes 인덱스(읽지 못했으면 빈 목록)
   * @param error 읽지 못한 까닭(읽었으면 null)
   * @param meta 읽은 테이블 정보(컬럼 · PK 등, 쿼리 작성 화면 컬럼 표용. 읽지 못했으면 null)
   */
  public record TableIndexes(
      String title, List<TableMeta.IndexInfo> indexes, String error, TableMeta meta) {}

  /**
   * @param parsed 조회 쿼리 구조를 해석했는지(못 했으면 결과 컬럼을 몰라 고를 수 없다)
   * @param candidates 고를 수 있는 컬럼(고른 검색칸이 저장 순서로 앞, 나머지는 결과 순서)
   * @param keywordCandidates 통합 검색에 넣을 수 있는 글자 컬럼(넣은 것이 저장 순서로 앞)
   * @param tables 인덱스 표(메뉴 테이블이 먼저)
   */
  public record SearchSetup(
      boolean parsed,
      List<Candidate> candidates,
      List<Candidate> keywordCandidates,
      List<TableIndexes> tables) {

    /** 인덱스를 못 쓰는 검색칸(고른 방식 기준, 모르는 것은 뺀다) - 메뉴 관리 화면 위 경고(사용자 요청 12-02) */
    public List<Candidate> slowFields() {
      return candidates.stream()
          .filter(Candidate::searchOn)
          .filter(c -> {
            var use = c.indexUse().get(c.operator());
            return use != null && use.known() && !use.ok();
          })
          .toList();
    }

    /** 통합 검색에 넣은 칸(대소문자 무시 부분 일치라 인덱스를 못 쓴다) */
    public List<Candidate> keywordFields() {
      return keywordCandidates.stream().filter(Candidate::keywordOn).toList();
    }
  }

  public SearchSetup setup(Menu menu) {
    var settings = SearchSettings.of(menu.getSearchSettings());
    var chosen = new HashMap<String, SearchOperator>();
    var items = new HashMap<String, SearchSettings.Item>();
    settings
        .fields()
        .forEach(item -> {
          chosen.put(item.label(), item.operator());
          items.put(item.label(), item);
        });
    var base = fieldService.get(menu.getDbTableId());
    var read =
        menu.getQueries().stream()
            .filter(q -> q.getKind() == QueryKind.READ)
            .findFirst()
            .orElseThrow();
    var adapter = resolver.resolve(base.getConnectionName());
    var analysis = adapter.analyzeRead(read.getQueryText());
    // 테이블 인덱스: 스키마.테이블(소문자) → 읽은 정보(못 읽으면 meta null)
    var tables = new LinkedHashMap<String, TableIndexes>();
    var metas = new HashMap<String, TableMeta>();
    readIndexes(adapter, base, base.getSchemaName(), base.getTableName(), tables, metas);
    var candidates = new ArrayList<Candidate>();
    var seen = new java.util.HashSet<String>();
    var fields = fieldService.lookup(base);
    for (var column : analysis.columns()) {
      if (column.kind() != ResultColumn.Kind.COLUMN || !seen.add(column.label())) {
        continue;
      }
      var field = fields.fieldOf(column);
      var inputType =
          field == null || field.getInputType() == null ? InputType.TEXT : field.getInputType();
      var meta =
          readIndexes(
              adapter,
              base,
              base.schemaOf(column.tableSchema()),
              column.tableName() == null ? base.getTableName() : column.tableName(),
              tables,
              metas);
      var operators = new ArrayList<>(SearchOperator.allowedFor(inputType));
      // 행을 가리키는 값(PK · unique)과 uuid 는 일부만 맞춰 찾을 일이 드물다 - 같음을 기본(첫 번째)으로
      var keyLike =
          (meta != null && meta.isKeyColumn(column.columnName()))
              || (field != null && "uuid".equalsIgnoreCase(field.getDataType()));
      if (keyLike && operators.remove(SearchOperator.EQUALS)) {
        operators.addFirst(SearchOperator.EQUALS);
      }
      var operator = chosen.get(column.label());
      var keywordAllowed = SearchOperator.isText(inputType);
      var indexUse = new LinkedHashMap<SearchOperator, IndexUse>();
      operators.forEach(o -> indexUse.put(o, indexUse(meta, column.columnName(), o)));
      var hasValueList = field != null && !field.valueOptionMap().isEmpty();
      var saved = items.get(column.label());
      candidates.add(
          new Candidate(
              column.label(),
              FieldService.headerOf(field, column.alias(), column.label()),
              inputType,
              List.copyOf(operators),
              operator != null,
              operator != null && operators.contains(operator) ? operator : operators.get(0),
              keywordAllowed,
              keywordAllowed && settings.keyword().contains(column.label()),
              indexUse,
              hasValueList,
              SearchSettings.Pick.resolve(saved == null ? null : saved.pick(), hasValueList),
              saved == null ? null : saved.values(),
              saved != null && saved.required()));
    }
    // 화면 순서: 고른 검색칸은 저장한 순서로 앞에, 나머지는 결과 순서. 통합 검색 대상도 저장한 순서로 앞에
    var fieldOrder = settings.fields().stream().map(SearchSettings.Item::label).toList();
    var keywordCandidates =
        candidates.stream()
            .filter(Candidate::keywordAllowed)
            .sorted(java.util.Comparator.comparingInt(c -> rank(settings.keyword(), c.label())))
            .toList();
    candidates.sort(java.util.Comparator.comparingInt(c -> rank(fieldOrder, c.label())));
    return new SearchSetup(
        analysis.parsed(), candidates, keywordCandidates, List.copyOf(tables.values()));
  }

  /** 저장한 목록 안 위치(없으면 맨 뒤 - 안정 정렬이라 결과 순서를 지킨다) */
  private static int rank(List<String> order, String label) {
    var index = order.indexOf(label);
    return index < 0 ? Integer.MAX_VALUE : index;
  }

  /** 테이블 인덱스를 한 번만 읽어 표 목록에 더한다. 못 읽으면 null(표에는 까닭을 남긴다) */
  private static TableMeta readIndexes(
      DatabaseAdapter adapter,
      DbTable base,
      String schema,
      String table,
      Map<String, TableIndexes> tables,
      Map<String, TableMeta> metas) {
    var key = ((schema == null ? "" : schema) + "." + table).toLowerCase();
    if (tables.containsKey(key)) {
      return metas.get(key);
    }
    var title = (schema == null ? "" : schema + ".") + table;
    try {
      var meta = adapter.readTable(new TableRef(base.getCatalogName(), schema, table));
      metas.put(key, meta);
      tables.put(key, new TableIndexes(title, meta.indexes(), null, meta));
      return meta;
    } catch (RuntimeException e) {
      tables.put(key, new TableIndexes(title, List.of(), Msg.t("index.readFailed"), null));
      return null;
    }
  }

  /**
   * 검색 방식 하나가 인덱스를 쓰는지. 실행 쿼리 모양을 따른다(ReadQueryRewriter): 포함 · 시작은 LOWER(컬럼) LIKE 라 컬럼에 인덱스가 있어도 못
   * 쓴다. 같음 · 범위는 그 컬럼이 어떤 인덱스의 첫 컬럼이면 쓴다. 실제로 쓸지는 DB 가 데이터 분포를 보고 정하므로 짐작이다.
   */
  public static IndexUse indexUse(TableMeta meta, String column, SearchOperator operator) {
    if (operator == SearchOperator.CONTAINS) {
      return new IndexUse(false, Msg.t("indexUse.contains"));
    }
    if (operator == SearchOperator.STARTS_WITH) {
      return new IndexUse(false, Msg.t("indexUse.startsWith"));
    }
    if (meta == null) {
      return new IndexUse(false, Msg.t("indexUse.unknown"), false);
    }
    String later = null;
    for (var index : meta.indexes()) {
      if (index.expression() || index.columns().isEmpty()) {
        continue;
      }
      if (index.columns().get(0).equals(column)) {
        return new IndexUse(
            true, Msg.t(index.partial() ? "indexUse.okPartial" : "indexUse.ok", index.name()));
      }
      if (later == null && index.columns().contains(column)) {
        later = index.name();
      }
    }
    return later == null
        ? new IndexUse(false, Msg.t("indexUse.none"))
        : new IndexUse(false, Msg.t("indexUse.notLeading", later));
  }

  /**
   * 저장. 고를 수 없는 컬럼 · 방식은 버린다(화면 값을 그대로 믿지 않는다). 아무것도 안 고르면 null 로 지운다.
   *
   * @param operators 결과 이름 → 고른 방식(검색칸으로 고른 것만, 방식이 null 이면 그 컬럼 기본)
   * @param keyword 통합 검색에 넣은 결과 이름
   */
  public void save(UUID menuId, Map<String, SearchOperator> operators, List<String> keyword) {
    var fields = new java.util.LinkedHashMap<String, FieldInput>();
    operators.forEach(
        (label, operator) -> fields.put(label, new FieldInput(operator, null, null, false)));
    saveFields(menuId, fields, keyword);
  }

  /**
   * @param fields 결과 이름 → 검색칸 입력(받은 순서가 검색 폼 순서). 고르기가 없거나 쓸 수 없으면 기본(값 목록이 있으면 LIST, 없으면 INPUT).
   *     검색용 값 목록은 CUSTOM 일 때만 남기고, 값을 안 적은 CUSTOM 은 INPUT 으로
   */
  public void saveFields(UUID menuId, Map<String, FieldInput> fields, List<String> keyword) {
    var menu = menuRepository.findById(menuId).orElseThrow();
    var byLabel = new HashMap<String, Candidate>();
    setup(menu).candidates().forEach(c -> byLabel.put(c.label(), c));
    // 받은 순서(화면에서 끌어 정한 순서)대로 남긴다
    var items = new ArrayList<SearchSettings.Item>();
    fields.forEach((label, input) -> {
      var candidate = byLabel.get(label);
      if (candidate == null) {
        return;
      }
      var pick = SearchSettings.Pick.resolve(input.pick(), candidate.hasValueList());
      var values =
          pick == SearchSettings.Pick.CUSTOM && input.values() != null && !input.values().isBlank()
              ? input.values().strip()
              : null;
      if (pick == SearchSettings.Pick.CUSTOM && values == null) {
        pick = SearchSettings.Pick.INPUT;
      }
      items.add(
          new SearchSettings.Item(
              label,
              candidate.operators().contains(input.operator())
                  ? input.operator()
                  : candidate.operators().get(0),
              pick,
              values,
              input.required()));
    });
    var keywordLabels = new ArrayList<String>();
    for (var label : keyword) {
      var candidate = byLabel.get(label);
      if (candidate != null && candidate.keywordAllowed() && !keywordLabels.contains(label)) {
        keywordLabels.add(label);
      }
    }
    var settings = new SearchSettings(items, keywordLabels);
    var before =
        SettingLogService.snapshot(
            menu.getSearchSettings() == null
                ? SearchSettings.EMPTY
                : SearchSettings.of(menu.getSearchSettings()));
    menu.setSearchSettings(settings.isEmpty() ? null : settings.toMap());
    menuRepository.save(menu);
    settingLog.record(
        Target.SEARCH,
        Action.UPDATE,
        menuId,
        menu.getName(),
        null,
        menuId,
        before,
        SettingLogService.snapshot(settings));
  }
}
