package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

/**
 * 가계부 화면 문구: 기본(영어)과 한국어 파일의 키가 같다.
 *
 * <p>2026-12-01 · 02 두 번, 스크립트로 키를 덧붙이다가 한국어 파일이 통째로 비었다 - 화면은 키 이름을 그대로 보여 주고 다른 테스트 수십 개가 엉뚱한 곳에서
 * 깨졌다. 한쪽에만 키를 넣은 경우도 같이 잡는다.
 */
class BookkeepingMessageKeyTest {

  private static Properties load(String name) throws IOException {
    var props = new Properties();
    try (InputStream in = Files.newInputStream(Path.of("src/main/resources", name))) {
      props.load(in);
    }
    return props;
  }

  @Test
  void 영어와_한국어_문구의_키가_같다() throws IOException {
    var base = new TreeSet<>(load("bookkeepingUiMessage.properties").stringPropertyNames());
    var ko = new TreeSet<>(load("bookkeepingUiMessage_ko.properties").stringPropertyNames());
    assertThat(ko).as("한국어 파일이 비었다").hasSizeGreaterThan(100);
    var onlyBase = new TreeSet<>(base);
    onlyBase.removeAll(ko);
    var onlyKo = new TreeSet<>(ko);
    onlyKo.removeAll(base);
    assertThat(onlyBase).as("한국어에 없는 키").isEmpty();
    assertThat(onlyKo).as("영어에 없는 키").isEmpty();
  }
}
