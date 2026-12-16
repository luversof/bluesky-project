package net.luversof.web.dynamiccrud2.domain;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/** 메뉴. 기준 테이블 하나 + 작업(READ 1개, INSERT · UPDATE · DELETE N 개). */
@Table("Menu")
public class Menu {

  @Id
  @Column("id")
  private UUID id;

  @Column("mainMenu_id")
  private UUID mainMenuId;

  /** 주소에 쓰는 이름(영문 소문자 · 숫자 · -). 같은 부모 안에서 유일 */
  @Column("code")
  private String code;

  /** 메뉴 등록 때 고른 기준 테이블 */
  @Column("dbTable_id")
  private UUID dbTableId;

  @Column("name")
  private String name;

  /** 역할 문자열 하나(예: ROLE_ADMIN). null = 로그인한 사용자 누구나 */
  @Column("authority")
  private String authority;

  /**
   * 사람이 정하는 설정(JSON, UDP-6627). 키: pageSize(목록 행 수, 늘 있음 - 옛 칸 이관 표시도 겸함) ·
   * searchSettings(SearchSettings 맵, 없으면 화면에서 정한 검색칸 없음) · listHidden(목록에서 숨길 결과 이름, 한 줄에 하나 - 자세히
   * · 수정에는 보인다) · enableExcel. 앱이 남기는 느린 조회 기록도 여기 둔다(DMT2 a48c57b - 테이블 · 칸을 늘리지 않는다):
   * readTimeouts · slowRead(MenuReadTimeouts). 설정이 아니라 망 복사로 보내지 않는다({@link #settingOptions})
   */
  @Column("options")
  private java.util.Map<String, Object> options = OptionMap.put(null, PAGE_SIZE, DEFAULT_PAGE_SIZE);

  static final String PAGE_SIZE = "pageSize";
  private static final int DEFAULT_PAGE_SIZE = 15;
  private static final String SEARCH_SETTINGS = "searchSettings";
  private static final String LIST_HIDDEN = "listHidden";
  private static final String ENABLE_EXCEL = "enableExcel";
  private static final String READ_TIMEOUTS = "readTimeouts";
  private static final String SLOW_READ = "slowRead";

  @Column("enableDisplay")
  private boolean enableDisplay = true;

  @Column("displayOrder")
  private int displayOrder;

  @CreatedDate
  @Column("createdDate")
  private Instant createdDate;

  @MappedCollection(idColumn = "menu_id")
  private Set<MenuQuery> queries = new LinkedHashSet<>();

  public String getCode() {
    return code;
  }

  public void setCode(String code) {
    this.code = code;
  }

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public UUID getMainMenuId() {
    return mainMenuId;
  }

  public void setMainMenuId(UUID mainMenuId) {
    this.mainMenuId = mainMenuId;
  }

  public UUID getDbTableId() {
    return dbTableId;
  }

  public void setDbTableId(UUID dbTableId) {
    this.dbTableId = dbTableId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getAuthority() {
    return authority;
  }

  public void setAuthority(String authority) {
    this.authority = authority;
  }

  public java.util.Map<String, Object> getOptions() {
    return options;
  }

  public void setOptions(java.util.Map<String, Object> options) {
    this.options = options;
  }

  public java.util.Map<String, Object> getSearchSettings() {
    return OptionMap.map(options, SEARCH_SETTINGS);
  }

  public void setSearchSettings(java.util.Map<String, Object> searchSettings) {
    options = OptionMap.put(options, SEARCH_SETTINGS, searchSettings);
  }

  public int getPageSize() {
    var pageSize = OptionMap.integer(options, PAGE_SIZE);
    return pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
  }

  public void setPageSize(int pageSize) {
    options = OptionMap.put(options, PAGE_SIZE, pageSize);
  }

  public String getListHidden() {
    return OptionMap.string(options, LIST_HIDDEN);
  }

  public void setListHidden(String listHidden) {
    options = OptionMap.put(options, LIST_HIDDEN, listHidden);
  }

  /** 목록에서 숨길 결과 이름들 */
  public Set<String> listHiddenLabels() {
    var listHidden = getListHidden();
    return listHidden == null
        ? Set.of()
        : new LinkedHashSet<>(
            listHidden.lines().map(String::strip).filter(s -> !s.isEmpty()).toList());
  }

  public boolean isEnableExcel() {
    return Boolean.TRUE.equals(OptionMap.bool(options, ENABLE_EXCEL));
  }

  public void setEnableExcel(boolean enableExcel) {
    options = OptionMap.put(options, ENABLE_EXCEL, enableExcel ? Boolean.TRUE : null);
  }

  /** 사용 화면 목록 조회가 시간 제한에 걸린 기록({"first","last","count"}, 없으면 null) */
  public java.util.Map<String, Object> getReadTimeouts() {
    return OptionMap.map(options, READ_TIMEOUTS);
  }

  public void setReadTimeouts(java.util.Map<String, Object> readTimeouts) {
    options = OptionMap.put(options, READ_TIMEOUTS, readTimeouts);
  }

  /** 마지막 느린 조회(시험 실행 · 사용 화면, {"at","key","seconds"}, 없으면 null) */
  public java.util.Map<String, Object> getSlowRead() {
    return OptionMap.map(options, SLOW_READ);
  }

  public void setSlowRead(java.util.Map<String, Object> slowRead) {
    options = OptionMap.put(options, SLOW_READ, slowRead);
  }

  /** 사람이 정하는 설정만(앱이 남긴 느린 조회 기록은 뺀다) - 망 복사로 보낼 때 */
  public java.util.Map<String, Object> settingOptions() {
    return OptionMap.put(OptionMap.put(options, READ_TIMEOUTS, null), SLOW_READ, null);
  }

  /** 사람이 정하는 설정을 통째로 바꾼다(망 복사로 받을 때). 느린 조회 기록은 이 DB 에서 잰 것이라 지금 것을 지킨다 */
  public void replaceSettingOptions(java.util.Map<String, Object> settings) {
    options =
        OptionMap.put(
            OptionMap.put(settings, READ_TIMEOUTS, getReadTimeouts()), SLOW_READ, getSlowRead());
  }

  public boolean isEnableDisplay() {
    return enableDisplay;
  }

  public void setEnableDisplay(boolean enableDisplay) {
    this.enableDisplay = enableDisplay;
  }

  public int getDisplayOrder() {
    return displayOrder;
  }

  public void setDisplayOrder(int displayOrder) {
    this.displayOrder = displayOrder;
  }

  public Instant getCreatedDate() {
    return createdDate;
  }

  public void setCreatedDate(Instant createdDate) {
    this.createdDate = createdDate;
  }

  public Set<MenuQuery> getQueries() {
    return queries;
  }

  public void setQueries(Set<MenuQuery> queries) {
    this.queries = queries;
  }
}
