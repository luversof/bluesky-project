package net.luversof.web.dynamiccrud2.admin.service;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import net.luversof.web.dynamiccrud2.adapter.ColumnMeta;
import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver;
import net.luversof.web.dynamiccrud2.adapter.ReadAnalysis.ResultColumn;
import net.luversof.web.dynamiccrud2.adapter.TableMeta;
import net.luversof.web.dynamiccrud2.adapter.TableRef;
import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.DbField;
import net.luversof.web.dynamiccrud2.domain.DbTable;
import net.luversof.web.dynamiccrud2.domain.InputType;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Action;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Target;
import net.luversof.web.dynamiccrud2.menu.service.ValueConverter;
import net.luversof.web.dynamiccrud2.repository.DbTableRepository;

/**
 * 테이블 단위 필드(DbTable · DbField) 등록 · 동기화. DB 에서 온 값(타입 · 주석 · 자동 증가)은 다시 읽을 때 갱신하고, 사용자가 고치는 값(라벨 ·
 * 입력 형식 · 필수 · 최대 길이)은 유지한다. 정렬 허용은 사용자가 바꾼 적 없을 때만 인덱스로 다시 정한다.
 */
@Service
public class FieldService {

  private final DbTableRepository dbTableRepository;
  private final DatabaseAdapterResolver resolver;
  private final SettingLogService settingLog;

  public FieldService(
      DbTableRepository dbTableRepository,
      DatabaseAdapterResolver resolver,
      SettingLogService settingLog) {
    this.dbTableRepository = dbTableRepository;
    this.resolver = resolver;
    this.settingLog = settingLog;
  }

  public DbTable get(UUID dbTableId) {
    return dbTableRepository.findById(dbTableId).orElseThrow();
  }

  /**
   * 테이블을 처음 쓰면 컬럼 전체를 등록하고, 이미 있으면(메뉴끼리 공유) 방금 읽은 컬럼으로 다시 맞춘다. 등록 뒤 DB 에 늘어난 컬럼이 필드에 없으면 자동 생성 쿼리에는
   * 들어가는데 타입 변환 없이 문자열로 바인딩돼 실패하기 때문(예: boolean 컬럼). 사용자가 고친 값은 유지된다.
   */
  public DbTable registerOrGet(String connectionName, TableMeta meta) {
    var existing = find(connectionName, meta.ref());
    if (existing != null) {
      sync(existing, meta, null);
      return dbTableRepository.save(existing);
    }
    var dbTable = newTable(connectionName, meta.ref());
    sync(dbTable, meta, null);
    return dbTableRepository.save(dbTable);
  }

  /** "컬럼 다시 읽기". DB 에서 컬럼이 늘거나 · 사라지거나 · 타입이 바뀌었으면 설정 변경 이력에 한 건(바뀐 게 없으면 남지 않는다, 사용자 결정 11-26) */
  public DbTable resync(UUID dbTableId) {
    var dbTable = get(dbTableId);
    var before = SettingLogService.columns(dbTable.getFields());
    sync(dbTable, readMeta(dbTable), null);
    var saved = dbTableRepository.save(dbTable);
    settingLog.record(
        Target.FIELD,
        Action.UPDATE,
        dbTableId,
        dbTable.getTableName(),
        null,
        null,
        before,
        SettingLogService.columns(dbTable.getFields()));
    return saved;
  }

  /** 지금 DB 의 컬럼 · 인덱스(필드 관리 화면의 인덱스 표 · 정렬 안내) */
  public TableMeta readMeta(DbTable dbTable) {
    return resolver
        .resolve(dbTable.getConnectionName())
        .readTable(
            new TableRef(
                dbTable.getCatalogName(), dbTable.getSchemaName(), dbTable.getTableName()));
  }

  /** 조인한 다른 테이블의 실제 컬럼: 그 테이블을 쓰인 컬럼만으로 등록(또는 빠진 컬럼만 추가)해 그 테이블 메뉴들과 라벨을 공유한다. */
  public DbTable ensureColumns(
      String connectionName, TableRef ref, Collection<String> columnNames) {
    var dbTable = find(connectionName, ref);
    if (dbTable != null
        && dbTable.getFields().stream()
            .map(DbField::getColumnName)
            .toList()
            .containsAll(columnNames)) {
      return dbTable;
    }
    var meta = resolver.resolve(connectionName).readTable(ref);
    if (dbTable == null) {
      dbTable = newTable(connectionName, meta.ref());
    }
    sync(dbTable, meta, columnNames);
    return dbTableRepository.save(dbTable);
  }

  /** 계산 · 함수 결과: 메뉴 테이블의 가상 필드(조회 전용)로 등록 */
  public DbTable ensureVirtual(UUID dbTableId, Collection<String> names) {
    var dbTable = get(dbTableId);
    var existing = new HashMap<String, DbField>();
    dbTable.getFields().forEach(f -> existing.put(f.getColumnName(), f));
    var order = dbTable.getFields().size();
    var changed = false;
    for (var name : names) {
      if (existing.containsKey(name)) {
        continue;
      }
      var field = new DbField();
      field.setColumnName(name);
      field.setVirtual(true);
      field.setInputType(InputType.TEXT);
      field.setDisplayOrder(order++);
      dbTable.getFields().add(field);
      changed = true;
    }
    return changed ? dbTableRepository.save(dbTable) : dbTable;
  }

  /**
   * 필드 화면에서 사용자가 고친 값. "필수" 는 받지 않는다 - 입력 필수는 작업마다 다를 수 있어(입력은 필수, 수정은 선택) 쿼리 화면 파라미터 설정 한 곳에서
   * 정한다(2026-11-19 사용자 결정, 필드의 required 는 DB NOT NULL 기록으로만 남음)
   */
  public DbTable updateField(
      UUID dbTableId,
      String columnName,
      String label,
      InputType inputType,
      Integer maxLength,
      boolean sortable,
      boolean updatable,
      String valueOptions,
      String dateFormat,
      String placeholder,
      String help) {
    return updateFields(
        dbTableId,
        List.of(
            new FieldEdit(
                columnName,
                label,
                inputType,
                maxLength,
                sortable,
                updatable,
                valueOptions,
                dateFormat,
                placeholder,
                help)));
  }

  /** 필드 한 줄의 고친 값({@link #updateField} 와 같은 항목) */
  public record FieldEdit(
      String columnName,
      String label,
      InputType inputType,
      Integer maxLength,
      boolean sortable,
      boolean updatable,
      String valueOptions,
      String dateFormat,
      String placeholder,
      String help) {}

  /**
   * 필드 여러 줄을 한 번에(필드 화면 "저장" - 줄마다 저장하면 다른 줄에서 고친 것이 사라졌다, 사용자 결정 12-02). 날짜 형식을 모두 먼저 검사해 하나라도 틀리면
   * 아무것도 바꾸지 않고, 테이블 한 번 저장으로 함께 반영한다. 이력은 바뀐 필드마다(바뀌지 않은 줄은 남지 않는다)
   */
  public DbTable updateFields(UUID dbTableId, List<FieldEdit> edits) {
    for (var edit : edits) {
      if (!ValueConverter.isDateFormat(edit.dateFormat())) {
        throw new IllegalArgumentException(
            Msg.t("admin.table.dateFormat.invalid", edit.dateFormat()));
      }
    }
    var dbTable = get(dbTableId);
    var befores = new java.util.ArrayList<Map<String, String>>();
    var fields = new java.util.ArrayList<DbField>();
    for (var edit : edits) {
      var field =
          dbTable.getFields().stream()
              .filter(f -> f.getColumnName().equals(edit.columnName()))
              .findFirst()
              .orElseThrow();
      befores.add(SettingLogService.snapshot(field));
      fields.add(field);
      field.setLabel(edit.label() == null || edit.label().isBlank() ? null : edit.label().strip());
      field.setInputType(edit.inputType());
      field.setMaxLength(edit.maxLength());
      // 브라우저 폼은 여러 줄 칸을 CRLF 로 보낸다 - 그대로 두면 같은 줄의 다른 칸만 고쳐도 값 목록이 바뀐 것으로 남았다(rc 12-02)
      field.setValueOptions(
          edit.valueOptions() == null ? null : edit.valueOptions().replace("\r\n", "\n").strip());
      field.setDateFormat(edit.dateFormat() == null ? null : edit.dateFormat().strip());
      field.setPlaceholder(edit.placeholder() == null ? null : edit.placeholder().strip());
      field.setHelp(edit.help() == null ? null : edit.help().replace("\r\n", "\n").strip());
      if (field.isSortable() != edit.sortable()) {
        field.setSortable(edit.sortable() && !field.isVirtual());
        field.setSortableUserSet(true);
      }
      if (field.isUpdatable() != edit.updatable()) {
        field.setUpdatable(edit.updatable());
        field.setUpdatableUserSet(true);
      }
    }
    var saved = dbTableRepository.save(dbTable);
    // 필드는 테이블 단위(여러 메뉴 공유): 대상 id = 테이블, 메뉴 이력에서는 그 메뉴 테이블의 필드 변경으로 보인다
    for (int i = 0; i < fields.size(); i++) {
      settingLog.record(
          Target.FIELD,
          Action.UPDATE,
          dbTableId,
          dbTable.getTableName() + "." + fields.get(i).getColumnName(),
          null,
          null,
          befores.get(i),
          SettingLogService.snapshot(fields.get(i)));
    }
    return saved;
  }

  private DbTable find(String connectionName, TableRef ref) {
    return dbTableRepository
        .findIdByLocation(connectionName, ref.catalog(), ref.schema(), ref.name())
        .flatMap(dbTableRepository::findById)
        .orElse(null);
  }

  private static DbTable newTable(String connectionName, TableRef ref) {
    var dbTable = new DbTable();
    dbTable.setConnectionName(connectionName);
    dbTable.setCatalogName(ref.catalog());
    dbTable.setSchemaName(ref.schema());
    dbTable.setTableName(ref.name());
    return dbTable;
  }

  /**
   * DB 정보를 필드에 반영한다.
   *
   * @param onlyColumns null 이면 컬럼 전체, 아니면 이 컬럼만 새로 추가(기존 필드 갱신은 항상)
   */
  private static void sync(DbTable dbTable, TableMeta meta, Collection<String> onlyColumns) {
    var existing = new HashMap<String, DbField>();
    dbTable.getFields().forEach(f -> existing.put(f.getColumnName(), f));
    var seen = new java.util.HashSet<String>();
    var order = 0;
    for (ColumnMeta column : meta.columns()) {
      seen.add(column.name());
      var field = existing.get(column.name());
      var sortable = meta.indexLeadingColumns().contains(column.name());
      // 행을 가리키는 값(PK · unique)과 DB 가 만드는 값(자동 증가)은 수정 작업에서 바꾸지 않는다
      var updatable = !meta.isKeyColumn(column.name()) && !column.autoIncrement();
      if (field == null) {
        if (onlyColumns != null && !onlyColumns.contains(column.name())) {
          order++;
          continue;
        }
        field = new DbField();
        field.setColumnName(column.name());
        field.setInputType(column.inputType());
        field.setRequired(column.required());
        field.setMaxLength(column.maxLength());
        field.setSortable(sortable);
        dbTable.getFields().add(field);
      } else {
        if (field.getInputType() == null) {
          // 입력 방식이 빈 필드(options 이관 전 상태)는 처음 등록할 때처럼 DB 정보로 채운다(DMT2 2814fe9)
          field.setInputType(column.inputType());
          field.setRequired(column.required());
          field.setMaxLength(column.maxLength());
        }
        if (!field.isSortableUserSet()) {
          field.setSortable(sortable);
        }
      }
      if (!field.isUpdatableUserSet()) {
        field.setUpdatable(updatable);
      }
      field.setDataType(column.typeName());
      field.setDbComment(column.comment());
      field.setAutoIncrement(column.autoIncrement());
      field.setMissingInDb(false);
      field.setDisplayOrder(order++);
    }
    for (var field : dbTable.getFields()) {
      if (!field.isVirtual() && !seen.contains(field.getColumnName())) {
        field.setMissingInDb(true);
      }
    }
    dbTable.setColumnsReadDate(Instant.now());
  }

  /**
   * 화면 제목: 필드 라벨 → 쿼리 별칭 → DB 주석 → 컬럼 이름(fallback). 제목은 테이블 필드 관리 한 곳에서 정하고, 별칭은 라벨이 없을 때만 제목이
   * 된다(2026-11-19 사용자 결정 - 예전엔 별칭이 라벨을 말없이 덮었다).
   */
  public static String headerOf(DbField field, String alias, String fallback) {
    // 작은따옴표 별칭(AS 'game')은 이름 모양이어도 메뉴의 칸 제목 - 같은 테이블을 쓰는 다른 메뉴 라벨 대신 그 제목을 보이게(DMT2 1e0a429)
    var title = net.luversof.web.dynamiccrud2.adapter.jdbc.ReadQueryRewriter.titleOf(alias);
    if (title != null && !title.equals(alias)) {
      return title;
    }
    // 사람이 읽으라고 쓴 별칭(AS 'Job 실행 ID' - 공백 · 한글 등 이름에 못 쓰는 글자)은 메뉴의 칸 제목이다 - 테이블 필드 라벨(여러 메뉴 공유)보다
    // 먼저(DMT2 6327f68)
    if (alias != null && !alias.matches("[A-Za-z0-9_$#@.]+")) {
      return alias;
    }
    if (field != null && field.getLabel() != null && !field.getLabel().isBlank()) {
      return field.getLabel();
    }
    if (alias != null) {
      return alias;
    }
    if (field == null) {
      return fallback;
    }
    if (field.getDbComment() != null && !field.getDbComment().isBlank()) {
      return field.getDbComment();
    }
    return field.getColumnName();
  }

  /** 조회 결과 컬럼의 필드를 찾는다. 한 화면을 그리는 동안 쓰고 버린다(조인한 다른 테이블은 한 번만 읽는다) */
  public Lookup lookup(DbTable base) {
    return new Lookup(base);
  }

  public final class Lookup {

    private final DbTable base;
    private final java.util.Map<String, java.util.Optional<DbTable>> others = new HashMap<>();

    private Lookup(DbTable base) {
      this.base = base;
    }

    /** 메뉴 테이블이면 그 필드, 조인한 다른 테이블이면 등록된 그 테이블 필드, 계산 결과면 메뉴 테이블의 가상 필드 */
    public DbField fieldOf(ResultColumn column) {
      var name =
          column.kind() == ResultColumn.Kind.EXPRESSION ? column.label() : column.columnName();
      return tableOf(column)
          .flatMap(
              t -> t.getFields().stream().filter(f -> f.getColumnName().equals(name)).findFirst())
          .orElse(null);
    }

    /** 필드가 있는 테이블(필드 관리 화면 링크용). 등록되지 않은 다른 테이블이면 빈 값 */
    public java.util.Optional<DbTable> tableOf(ResultColumn column) {
      if (column.kind() == ResultColumn.Kind.EXPRESSION
          || column.tableName() == null
          || column.tableName().equalsIgnoreCase(base.getTableName())) {
        return java.util.Optional.of(base);
      }
      return others.computeIfAbsent(
          column.tableName().toLowerCase(),
          key ->
              dbTableRepository
                  .findIdByLocation(
                      base.getConnectionName(),
                      base.getCatalogName(),
                      base.schemaOf(column.tableSchema()),
                      column.tableName())
                  .flatMap(dbTableRepository::findById));
    }
  }
}
