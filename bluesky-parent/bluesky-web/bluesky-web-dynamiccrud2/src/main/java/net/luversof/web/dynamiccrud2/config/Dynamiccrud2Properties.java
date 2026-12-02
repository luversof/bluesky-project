package net.luversof.web.dynamiccrud2.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * dynamiccrud2 설정. 실행 한도는 메뉴별로 바꾸지 않는다.
 *
 * @param queryTimeoutSeconds 쿼리 타임아웃(초)
 * @param pageMaxRows 목록 한 페이지 최대 행 수
 * @param excelMaxRows 엑셀 내려받기 최대 행 수
 * @param connectionInfoConnection connectionInfo 저장소 자체를 가리키는 connection 이름(connection 목록 조회용)
 * @param rowSignKey 목록 행 서명 키(RowSigner). 비우면 설정 DB 의 망복사 키에서 뽑는다(NetCopyKeys.secret) - replica 가
 *     여럿이어도 같은 키라 보통은 넣지 않는다
 * @param netName 이 망 이름(망복사 표의 받는 망 · 보낸 망 머리글). 망복사를 쓰지 않으면 비워 둔다
 * @param netcopyTargets 망복사로 내보낼 수 있는 망: 이름 → 그 망 dynamiccrud2 주소. 없으면 내보내기 단추가 없다
 * @param netcopySources 망복사를 받아 주는 망: 이름 → 그 망 화면 주소(브라우저 요청을 받아 줄 출처, CORS) · 공개 키(그 망 내보내기 화면에
 *     보이는 값 - 표 서명 확인)
 * @param listTimeoutSeconds 사용 화면 목록 조회(건수 + 한 페이지)의 시간 제한(초, 기본 10). 앞단 프록시 응답 제한보다 짧아야 화면이 끊기지 않고
 *     까닭이 보인다
 * @param listConcurrency 연결마다 동시에 도는 사용 화면 목록 조회 수 상한(기본 5). 넘으면 기다리지 않고 "몰려 있음" 안내 - 느린 조회가 그 연결을
 *     다 써서 다른 메뉴까지 멈추지 않게
 */
@ConfigurationProperties("bluesky.dynamiccrud2")
public record Dynamiccrud2Properties(
    Integer queryTimeoutSeconds,
    Integer pageMaxRows,
    Integer excelMaxRows,
    String connectionInfoConnection,
    String rowSignKey,
    String netName,
    java.util.Map<String, String> netcopyTargets,
    java.util.Map<String, NetCopySource> netcopySources,
    Integer listTimeoutSeconds,
    Integer listConcurrency) {

  /** 망복사를 보내 오는 망 */
  public record NetCopySource(String url, String publicKey) {}

  public Dynamiccrud2Properties {
    queryTimeoutSeconds = queryTimeoutSeconds == null ? 30 : queryTimeoutSeconds;
    pageMaxRows = pageMaxRows == null ? 1000 : pageMaxRows;
    excelMaxRows = excelMaxRows == null ? 100_000 : excelMaxRows;
    connectionInfoConnection =
        connectionInfoConnection == null ? "connectioninfo" : connectionInfoConnection;
    netName = netName == null || netName.isBlank() ? null : netName.strip();
    netcopyTargets =
        netcopyTargets == null ? java.util.Map.of() : java.util.Map.copyOf(netcopyTargets);
    netcopySources =
        netcopySources == null ? java.util.Map.of() : java.util.Map.copyOf(netcopySources);
    listTimeoutSeconds = listTimeoutSeconds == null ? 10 : listTimeoutSeconds;
    listConcurrency = listConcurrency == null ? 5 : listConcurrency;
  }
}
