package net.luversof.web.dynamiccrud2.netcopy;

import java.util.List;
import java.util.Map;

/**
 * 망복사로 보내는 설정(UDP-6625). id 는 망마다 달라 보내지 않고, 받는 망은 code 경로(프로젝트/대메뉴/메뉴)와 테이블 위치(연결 이름 + 카탈로그 + 스키마
 * + 테이블)로 짝을 짓는다. 사람이 정하는 설정은 엔티티의 options 를 그대로 싣는다(UDP-6627).
 */
public record SettingsBundle(List<ProjectItem> projects, List<TableItem> tables) {

  public record ProjectItem(
      String code,
      String name,
      int displayOrder,
      boolean enableDisplay,
      List<MainMenuItem> mainMenus) {}

  public record MainMenuItem(
      String code, String name, int displayOrder, boolean enableDisplay, List<MenuItem> menus) {}

  public record MenuItem(
      String code,
      String name,
      String authority,
      int displayOrder,
      boolean enableDisplay,
      Map<String, Object> options,
      TableRefItem table,
      List<QueryItem> queries) {}

  public record QueryItem(
      String kind,
      String name,
      String queryText,
      Map<String, Object> paramSettings,
      String authority,
      int displayOrder) {}

  public record TableRefItem(
      String connectionName, String catalogName, String schemaName, String tableName) {

    public String display() {
      return connectionName
          + " / "
          + (catalogName == null ? "" : catalogName + ".")
          + (schemaName == null ? "" : schemaName + ".")
          + tableName;
    }
  }

  /** 메뉴가 쓰는 테이블의 필드 설정(여러 메뉴가 같은 테이블을 쓰면 한 번만) */
  public record TableItem(TableRefItem ref, Map<String, Object> options, List<FieldItem> fields) {}

  public record FieldItem(String columnName, boolean virtual, Map<String, Object> options) {}
}
