package net.luversof.web.dynamiccrud2.netcopy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class NetCopyTicketTest {

  private static KeyPair pair() throws Exception {
    return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
  }

  private static String ticket(KeyPair pair, String json) throws Exception {
    var signature = Signature.getInstance("Ed25519");
    signature.initSign(pair.getPrivate());
    signature.update(json.getBytes(StandardCharsets.UTF_8));
    return Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign()) + "." + json;
  }

  @Test
  void verifiesOnlyWithSenderPublicKey() throws Exception {
    var sender = pair();
    var json =
        "{\"user\":\"tester\",\"target\":\"sb\",\"kind\":\"settings\",\"hash\":\""
            + NetCopyTicket.hash("{}")
            + "\",\"expiresAt\":"
            + (Instant.now().getEpochSecond() + 60)
            + "}";
    var ticket = ticket(sender, json);
    var publicKey = Base64.getEncoder().encodeToString(sender.getPublic().getEncoded());
    var claims = NetCopyTicket.verify(publicKey, ticket);
    assertThat(claims.user()).isEqualTo("tester");
    assertThat(claims.hash()).isEqualTo(NetCopyTicket.hash("{}"));
    // 다른 망 키 · 브라우저에서 고친 표는 통과하지 못한다
    var other = Base64.getEncoder().encodeToString(pair().getPublic().getEncoded());
    assertThatThrownBy(() -> NetCopyTicket.verify(other, ticket))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> NetCopyTicket.verify(publicKey, ticket.replace("tester", "admin")))
        .isInstanceOf(IllegalArgumentException.class);
    // 기한이 지난 표
    var expired = ticket(sender, json.replaceAll("\"expiresAt\":\\d+", "\"expiresAt\":1"));
    assertThatThrownBy(() -> NetCopyTicket.verify(publicKey, expired))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
