package net.luversof.web.dynamiccrud2.domain;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 테이블 단위 필드 메타(DbTable 묶음의 하위). 키는 (dbTable_id, columnName). PK · unique 는 저장하지 않고 쓸 때 DB 에서 읽는다.
 */
@Table("DbField")
public class DbField {

  @Column("columnName")
  private String columnName;

  /** 계산 · 함수 결과처럼 DB 에 없는 조회 전용 필드 */
  @Column("virtual")
  private boolean virtual;

  @Column("dbComment")
  private String dbComment;

  /** DB 가 알려 준 타입 이름 */
  @Column("dataType")
  private String dataType;

  @Column("autoIncrement")
  private boolean autoIncrement;

  /** 다시 읽었을 때 DB 에서 사라진 컬럼 */
  @Column("missingInDb")
  private boolean missingInDb;

  @Column("displayOrder")
  private int displayOrder;

  /**
   * 사람이 정하는 설정(JSON). 새 설정은 열을 늘리지 않고 여기 키로 더한다(2026-11-23 · 11-30 사용자 결정 - DB 가 쓰는 값 · DB 메타에서 읽는
   * 값만 열, UDP-6627). 키: label(사용자 지정 라벨, 화면 제목 = 쿼리 별칭 → label → dbComment → columnName) ·
   * inputType(늘 있음 - 옛 칸 이관 표시도 겸함) · required · maxLength · sortable · sortableUserSet(사용자가 바꿨으면
   * "컬럼 다시 읽기" 가 덮어쓰지 않는다) · updatable(수정 작업에서 값을 바꿀 수 있는가, PK · unique · 자동 증가는 처음에 false. 없으면 아직
   * 정하지 않은 것 - 사용 화면이 처음 쓸 때 "컬럼 다시 읽기" 로 채운다) · updatableUserSet · valueOptions · dateFormat ·
   * placeholder · help(입력 · 수정 · 검색칸 예시 글자와 입력 폼 라벨 옆 도움말 - DMT2 5ad706c)
   */
  @Column("options")
  private java.util.Map<String, Object> options;

  static final String INPUT_TYPE = "inputType";
  private static final String LABEL = "label";
  private static final String REQUIRED = "required";
  private static final String MAX_LENGTH = "maxLength";
  private static final String SORTABLE = "sortable";
  private static final String SORTABLE_USER_SET = "sortableUserSet";
  private static final String UPDATABLE = "updatable";
  private static final String UPDATABLE_USER_SET = "updatableUserSet";
  private static final String VALUE_OPTIONS = "valueOptions";
  private static final String DATE_FORMAT = "dateFormat";
  private static final String PLACEHOLDER = "placeholder";
  private static final String HELP = "help";

  public java.util.Map<String, Object> getOptions() {
    return options;
  }

  public void setOptions(java.util.Map<String, Object> options) {
    this.options = options;
  }

  private String option(String key) {
    return OptionMap.string(options, key);
  }

  private void setOption(String key, Object value) {
    options = OptionMap.put(options, key, value);
  }

  /** 기본값 false 인 설정은 true 일 때만 키를 둔다 */
  private boolean flag(String key) {
    return Boolean.TRUE.equals(OptionMap.bool(options, key));
  }

  private void setFlag(String key, boolean value) {
    setOption(key, value ? Boolean.TRUE : null);
  }

  /**
   * 값 목록: 한 줄에 "저장값=표시" (= 가 없으면 저장값을 그대로 보인다). 있으면 목록 칸은 표시 글자로 보이고, 검색칸 · 작업 입력칸은 이 목록의 셀렉트가 된다
   */
  public String getValueOptions() {
    return option(VALUE_OPTIONS);
  }

  public void setValueOptions(String valueOptions) {
    setOption(VALUE_OPTIONS, valueOptions);
  }

  /** 날짜 · 일시 필드의 목록 표시 형식(DateTimeFormatter 패턴, 예: yyyy.MM.dd). 없으면 기본 모양 */
  public String getDateFormat() {
    return option(DATE_FORMAT);
  }

  public void setDateFormat(String dateFormat) {
    setOption(DATE_FORMAT, dateFormat);
  }

  /** 입력 · 수정 · 검색칸에 흐리게 보이는 예시 글자 */
  public String getPlaceholder() {
    return option(PLACEHOLDER);
  }

  public void setPlaceholder(String placeholder) {
    setOption(PLACEHOLDER, placeholder);
  }

  /** 입력 · 수정 폼 라벨 옆 ⓘ 도움말 */
  public String getHelp() {
    return option(HELP);
  }

  public void setHelp(String help) {
    setOption(HELP, help);
  }

  /** 값 목록을 저장값 → 표시(적은 순서)로. 없으면 빈 맵 */
  public java.util.Map<String, String> valueOptionMap() {
    return parseValueOptions(getValueOptions());
  }

  /** "저장값=표시" 줄들을 저장값 → 표시(적은 순서)로. = 가 없으면 저장값을 그대로 보인다. 검색 설정의 검색용 값 목록도 같은 형식 */
  public static java.util.Map<String, String> parseValueOptions(String valueOptions) {
    var map = new java.util.LinkedHashMap<String, String>();
    if (valueOptions == null) {
      return map;
    }
    for (var line : valueOptions.split("\\R")) {
      if (line.isBlank()) {
        continue;
      }
      var eq = line.indexOf('=');
      var value = (eq < 0 ? line : line.substring(0, eq)).strip();
      map.putIfAbsent(value, eq < 0 ? value : line.substring(eq + 1).strip());
    }
    return map;
  }

  public String getColumnName() {
    return columnName;
  }

  public void setColumnName(String columnName) {
    this.columnName = columnName;
  }

  public boolean isVirtual() {
    return virtual;
  }

  public void setVirtual(boolean virtual) {
    this.virtual = virtual;
  }

  public String getLabel() {
    return option(LABEL);
  }

  public void setLabel(String label) {
    setOption(LABEL, label);
  }

  public String getDbComment() {
    return dbComment;
  }

  public void setDbComment(String dbComment) {
    this.dbComment = dbComment;
  }

  public String getDataType() {
    return dataType;
  }

  public void setDataType(String dataType) {
    this.dataType = dataType;
  }

  public InputType getInputType() {
    var inputType = option(INPUT_TYPE);
    return inputType == null ? null : InputType.valueOf(inputType);
  }

  public void setInputType(InputType inputType) {
    setOption(INPUT_TYPE, inputType == null ? null : inputType.name());
  }

  public boolean isRequired() {
    return flag(REQUIRED);
  }

  public void setRequired(boolean required) {
    setFlag(REQUIRED, required);
  }

  public Integer getMaxLength() {
    return OptionMap.integer(options, MAX_LENGTH);
  }

  public void setMaxLength(Integer maxLength) {
    setOption(MAX_LENGTH, maxLength);
  }

  public boolean isAutoIncrement() {
    return autoIncrement;
  }

  public void setAutoIncrement(boolean autoIncrement) {
    this.autoIncrement = autoIncrement;
  }

  public boolean isSortable() {
    return flag(SORTABLE);
  }

  public void setSortable(boolean sortable) {
    setFlag(SORTABLE, sortable);
  }

  public boolean isSortableUserSet() {
    return flag(SORTABLE_USER_SET);
  }

  public void setSortableUserSet(boolean sortableUserSet) {
    setFlag(SORTABLE_USER_SET, sortableUserSet);
  }

  public Boolean getUpdatable() {
    return OptionMap.bool(options, UPDATABLE);
  }

  /** false 도 뜻이 있어(바꿀 수 없음) 그대로 둔다. null = 아직 정하지 않음 */
  public void setUpdatable(Boolean updatable) {
    setOption(UPDATABLE, updatable);
  }

  /** 수정 작업에서 바꿀 수 있는가(정하지 않았으면 바꿀 수 있는 것으로 본다) */
  public boolean isUpdatable() {
    return !Boolean.FALSE.equals(getUpdatable());
  }

  public boolean isUpdatableUserSet() {
    return flag(UPDATABLE_USER_SET);
  }

  public void setUpdatableUserSet(boolean updatableUserSet) {
    setFlag(UPDATABLE_USER_SET, updatableUserSet);
  }

  public boolean isMissingInDb() {
    return missingInDb;
  }

  public void setMissingInDb(boolean missingInDb) {
    this.missingInDb = missingInDb;
  }

  public int getDisplayOrder() {
    return displayOrder;
  }

  public void setDisplayOrder(int displayOrder) {
    this.displayOrder = displayOrder;
  }
}
