package net.luversof.web.dynamiccrud.config;

import java.util.Map;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

import io.github.luversof.boot.connectioninfo.ConnectionInfoUtil;
import io.github.luversof.boot.jdbc.datasource.context.RoutingDataSourceContextHolder;
import net.luversof.web.dynamiccrud.setting.service.eventadmin.EventAdminConstant;

/**
 * 서비스가 {@link RoutingDataSourceContextHolder} 에 넣은 connection 이름으로 DataSource 를 고른다.
 *
 * <p>설정에 미리 적지 않은 connection 도 쓰므로 bluesky-boot 의 routingDataSource(빈 이름으로 고름) 대신 이 빈을 둔다. 처음 보는
 * 이름은 {@link ConnectionInfoUtil} 이 만들어 registry 에 올린다. 이름이 없으면 설정 DB({@link
 * EventAdminConstant#DATASOURCE_NAME})를 쓴다.
 */
@Configuration
public class DynamicCrudRoutingDataSourceConfig {

  @Bean
  @Primary
  DataSource routingDataSource() {
    var routingDataSource = new ConnectionInfoRoutingDataSource();
    routingDataSource.setTargetDataSources(Map.of());
    routingDataSource.afterPropertiesSet();
    // 트랜잭션 시작 시점이 아니라 첫 쿼리 때 연결을 잡아, 그 사이 정한 lookup key 를 따른다
    return new LazyConnectionDataSourceProxy(routingDataSource);
  }

  static class ConnectionInfoRoutingDataSource extends AbstractRoutingDataSource {

    @Override
    protected Object determineCurrentLookupKey() {
      var lookupKey = RoutingDataSourceContextHolder.getContext().getLookupKey();
      return lookupKey == null ? EventAdminConstant.DATASOURCE_NAME : lookupKey;
    }

    @Override
    protected DataSource determineTargetDataSource() {
      var connectionName = (String) determineCurrentLookupKey();
      var dataSource = ConnectionInfoUtil.getConnection(connectionName, DataSource.class);
      if (dataSource == null) {
        throw new IllegalStateException(
            "Cannot determine target DataSource for lookup key [" + connectionName + "]");
      }
      return dataSource;
    }
  }
}
