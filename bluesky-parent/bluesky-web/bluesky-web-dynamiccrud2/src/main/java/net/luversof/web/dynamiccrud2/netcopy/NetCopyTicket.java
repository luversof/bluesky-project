package net.luversof.web.dynamiccrud2.netcopy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * 망복사 표(UDP-6625). 보내는 망 서버가 권한을 확인한 뒤 "누른 사람 · 받는 망 · 종류 · 보낼 내용의 해시 · 기한"에 이 망 개인 키로 서명하고, 브라우저가
 * 내용과 함께 받는 망에 직접 보낸다(사용자 결정 11-30 - 망끼리 서버는 서로 닿지 않는다). 받는 망은 로그인 · 권한을 따지지 않고, 자기 설정에 적힌 보내는 망 공개
 * 키로 서명만 확인한다 - 브라우저에서 표나 내용을 고치면 통과하지 못한다.
 */
@Component
public class NetCopyTicket {

  static final long VALID_SECONDS = 600;

  private static final JsonMapper JSON = JsonMapper.builder().build();

  public record Claims(String user, String target, String kind, String hash, long expiresAt) {}

  private final NetCopyKeys keys;

  public NetCopyTicket(NetCopyKeys keys) {
    this.keys = keys;
  }

  /** 서명.JSON */
  public String issue(String user, String target, String kind, String body) {
    var json =
        JSON.writeValueAsString(
            new Claims(
                user, target, kind, hash(body), Instant.now().getEpochSecond() + VALID_SECONDS));
    return keys.sign(json) + "." + json;
  }

  /**
   * 받는 망: 보낸 망 공개 키로 서명 · 기한을 확인한다.
   *
   * @throws IllegalArgumentException 서명이 맞지 않거나 기한이 지났을 때
   */
  public static Claims verify(String publicKey, String ticket) {
    var dot = ticket == null ? -1 : ticket.indexOf('.');
    if (dot <= 0
        || !NetCopyKeys.verify(publicKey, ticket.substring(dot + 1), ticket.substring(0, dot))) {
      throw new IllegalArgumentException("bad signature");
    }
    var claims = JSON.readValue(ticket.substring(dot + 1), Claims.class);
    if (claims.expiresAt() < Instant.now().getEpochSecond()) {
      throw new IllegalArgumentException("ticket expired");
    }
    return claims;
  }

  public static String hash(String body) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
