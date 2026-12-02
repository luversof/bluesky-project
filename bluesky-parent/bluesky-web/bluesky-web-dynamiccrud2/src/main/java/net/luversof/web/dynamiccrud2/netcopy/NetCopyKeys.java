package net.luversof.web.dynamiccrud2.netcopy;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 망복사 서명 키(UDP-6625, 사용자 결정 11-30): 이 망 설정 DB 의 NetCopyKey 행 하나. 없으면 처음 쓸 때 Ed25519 키 쌍을 만든다(pod 가
 * 여럿이면 먼저 넣은 쪽을 다시 읽는다). 받는 망은 이 망 공개 키를 자기 설정에 적어 두고 확인만 한다 - 망끼리 비밀 값을 나누지 않는다.
 */
@Component
public class NetCopyKeys {

  private static final String ALGORITHM = "Ed25519";
  private static final String ID = "default";

  private record Pair(PrivateKey privateKey, String publicKey) {}

  private final NamedParameterJdbcOperations jdbc;
  private final TransactionTemplate transaction;
  private volatile Pair pair;

  public NetCopyKeys(
      NamedParameterJdbcOperations jdbc,
      @Qualifier("dynamiccrud2TransactionManager") PlatformTransactionManager transactionManager) {
    this.jdbc = jdbc;
    this.transaction = new TransactionTemplate(transactionManager);
  }

  /** 이 망 공개 키(Base64 X.509) - 관리 화면에 보이고 받는 망 설정에 적는 값 */
  public String publicKey() {
    return pair().publicKey();
  }

  public String sign(String text) {
    try {
      var signature = Signature.getInstance(ALGORITHM);
      signature.initSign(pair().privateKey());
      signature.update(text.getBytes(StandardCharsets.UTF_8));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  /**
   * 이 망 개인 키에서 뽑은 용도별 비밀(SHA-256(용도 · 0 · 개인 키)). 같은 설정 DB 를 쓰는 pod 는 모두 같은 값 - 목록 행 서명
   * 키(RowSigner)가 설정 없이 replica 여럿에서 맞는다(UDP-6555 live 준비). 개인 키 자체는 밖으로 내보내지 않는다
   */
  public byte[] secret(String purpose) {
    try {
      var digest = java.security.MessageDigest.getInstance("SHA-256");
      digest.update(purpose.getBytes(StandardCharsets.UTF_8));
      digest.update((byte) 0);
      return digest.digest(pair().privateKey().getEncoded());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  /** 다른 망이 서명했는지 그 망 공개 키로 확인 */
  public static boolean verify(String publicKey, String text, String signatureText) {
    try {
      var key =
          KeyFactory.getInstance(ALGORITHM)
              .generatePublic(
                  new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey.strip())));
      var signature = Signature.getInstance(ALGORITHM);
      signature.initVerify(key);
      signature.update(text.getBytes(StandardCharsets.UTF_8));
      return signature.verify(Base64.getUrlDecoder().decode(signatureText));
    } catch (GeneralSecurityException | IllegalArgumentException e) {
      return false;
    }
  }

  private Pair pair() {
    var current = pair;
    if (current == null) {
      synchronized (this) {
        if (pair == null) {
          pair = loadOrCreate();
        }
        current = pair;
      }
    }
    return current;
  }

  /** 설정 DB 연결은 autocommit 이 꺼져 있어 트랜잭션 안에서 넣는다 */
  private Pair loadOrCreate() {
    var row = load();
    if (row == null) {
      try {
        var generated = KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
        var encoder = Base64.getEncoder();
        var params =
            Map.<String, Object>of(
                "id", ID,
                "privateKey", encoder.encodeToString(generated.getPrivate().getEncoded()),
                "publicKey", encoder.encodeToString(generated.getPublic().getEncoded()),
                "createdDate", Timestamp.from(Instant.now()));
        transaction.executeWithoutResult(status ->
            jdbc.update(
                "INSERT INTO \"NetCopyKey\" (\"id\", \"privateKey\", \"publicKey\", \"createdDate\") VALUES (:id, :privateKey, :publicKey, :createdDate)",
                params));
      } catch (DuplicateKeyException e) {
        // 다른 pod 가 먼저 만들었다 - 그 키를 쓴다
      } catch (GeneralSecurityException e) {
        throw new IllegalStateException(e);
      }
      row = load();
    }
    try {
      var privateKey =
          KeyFactory.getInstance(ALGORITHM)
              .generatePrivate(
                  new PKCS8EncodedKeySpec(
                      Base64.getDecoder().decode(row.get("privateKey").toString())));
      return new Pair(privateKey, row.get("publicKey").toString());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private Map<String, Object> load() {
    var rows =
        jdbc.queryForList(
            "SELECT \"privateKey\", \"publicKey\" FROM \"NetCopyKey\" WHERE \"id\" = :id",
            Map.of("id", ID));
    return rows.isEmpty() ? null : rows.getFirst();
  }
}
