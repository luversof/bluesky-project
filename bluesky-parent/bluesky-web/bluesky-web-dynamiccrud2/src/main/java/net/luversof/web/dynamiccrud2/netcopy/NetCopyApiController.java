package net.luversof.web.dynamiccrud2.netcopy;

import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import net.luversof.web.dynamiccrud2.config.Dynamiccrud2Properties;
import net.luversof.web.dynamiccrud2.config.Msg;
import tools.jackson.databind.json.JsonMapper;

/**
 * 받는 망: 보내는 망 화면(브라우저)이 직접 부르는 망복사 주소(UDP-6625). 로그인 없이 부르지만 요청의 표를 자기 설정(dmt.netcopy-sources)에 적힌
 * 보내는 망 공개 키로 확인한다 - 보낸 망 이름(머리글)을 꾸며도 그 망 개인 키가 없으면 통과하지 못한다. 브라우저 요청은 설정에 적힌 보내는 망 주소에서만
 * 받는다(CORS).
 */
@RestController
@RequestMapping("/netcopy/api")
class NetCopyApiController {

  private static final Logger LOG = LoggerFactory.getLogger(NetCopyApiController.class);

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final NetCopySettingsService settings;
  private final NetCopyDataService data;
  private final Dynamiccrud2Properties properties;

  NetCopyApiController(
      NetCopySettingsService settings, NetCopyDataService data, Dynamiccrud2Properties properties) {
    this.settings = settings;
    this.data = data;
    this.properties = properties;
  }

  /** 보내는 망 화면 주소에서 오는 브라우저 요청만 */
  @Configuration
  static class Cors implements WebMvcConfigurer {
    private final Dynamiccrud2Properties properties;

    Cors(Dynamiccrud2Properties properties) {
      this.properties = properties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
      var origins =
          properties.netcopySources().values().stream()
              .map(Dynamiccrud2Properties.NetCopySource::url)
              .filter(Objects::nonNull)
              .toArray(String[]::new);
      if (origins.length > 0) {
        registry
            .addMapping("/netcopy/api/**")
            .allowedOrigins(origins)
            .allowedMethods("POST")
            .allowedHeaders("Content-Type", NetCopySender.SOURCE_HEADER);
      }
    }
  }

  /** 설정 검사(check) · 저장(apply) */
  @PostMapping(value = "/settings/{action}", produces = MediaType.APPLICATION_JSON_VALUE)
  ResponseEntity<String> settings(
      @PathVariable String action,
      @RequestHeader(NetCopySender.SOURCE_HEADER) String source,
      @RequestBody NetCopySender.Envelope envelope) {
    if (!"check".equals(action) && !"apply".equals(action)) {
      return ResponseEntity.notFound().build();
    }
    String actor;
    try {
      actor = verifiedActor(source, envelope, "settings");
    } catch (RuntimeException e) {
      LOG.warn("netcopy rejected from {}: {}", source, e.getMessage());
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .contentType(MediaType.TEXT_PLAIN)
          .body(e.getMessage());
    }
    var bundle = JSON.readValue(envelope.bundle(), SettingsBundle.class);
    var result = settings.run(bundle, actor, "apply".equals(action));
    LOG.info(
        "netcopy settings {} from {} by {}: {} items, {} failures, applied={}",
        action,
        source,
        actor,
        result.items().size(),
        result.failures(),
        result.applied());
    return ResponseEntity.ok(JSON.writeValueAsString(result));
  }

  /** 데이터 검사(check) · 저장(apply), UDP-6626 */
  @PostMapping(value = "/data/{action}", produces = MediaType.APPLICATION_JSON_VALUE)
  ResponseEntity<String> data(
      @PathVariable String action,
      @RequestHeader(NetCopySender.SOURCE_HEADER) String source,
      @RequestBody NetCopySender.Envelope envelope) {
    if (!"check".equals(action) && !"apply".equals(action)) {
      return ResponseEntity.notFound().build();
    }
    String actor;
    try {
      actor = verifiedActor(source, envelope, "data");
    } catch (RuntimeException e) {
      LOG.warn("netcopy rejected from {}: {}", source, e.getMessage());
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .contentType(MediaType.TEXT_PLAIN)
          .body(e.getMessage());
    }
    var bundle = JSON.readValue(envelope.bundle(), DataBundle.class);
    var result = data.run(bundle, actor, "apply".equals(action));
    LOG.info(
        "netcopy data {} {} from {} by {}: {} rows, {} failures",
        action,
        bundle.path(),
        source,
        actor,
        result.items().size(),
        result.failures());
    return ResponseEntity.ok(JSON.writeValueAsString(result));
  }

  /** 보낸 망 공개 키로 표를 확인해 누른 사람을 얻는다. 받는 망 · 종류 · 내용 해시가 맞지 않으면 거절 */
  private String verifiedActor(String source, NetCopySender.Envelope envelope, String kind) {
    var known = properties.netcopySources().get(source);
    if (known == null || known.publicKey() == null || known.publicKey().isBlank()) {
      throw new IllegalArgumentException(Msg.t("netcopy.reject.source", source));
    }
    NetCopyTicket.Claims claims;
    try {
      claims = NetCopyTicket.verify(known.publicKey(), envelope.ticket());
    } catch (RuntimeException e) {
      throw new IllegalArgumentException(Msg.t("netcopy.reject.ticket", e.getMessage()), e);
    }
    if (!Objects.equals(claims.target(), properties.netName())
        || !kind.equals(claims.kind())
        || !NetCopyTicket.hash(envelope.bundle()).equals(claims.hash())) {
      throw new IllegalArgumentException(Msg.t("netcopy.reject.ticket", "target/kind/hash"));
    }
    return Msg.t("netcopy.actor", claims.user(), source);
  }
}
