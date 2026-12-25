package net.luversof.web.gate.poe;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.poe.dto.PoeUpgradeGuide;
import net.luversof.web.gate.poe2.dto.Poe2;

/**
 * 오래 도는 작업을 보던 중 서버가 다시 뜬 경우 — 배포 한 번에 가이드가 "연결하지 못했습니다" 로 굳거나 빈칸이 됐다(2026-12-25). 응답이 없으면 기다린다고,
 * 작업이 사라졌으면 다시 실행하라고 알린다.
 */
class PoeJobInterruptedTest {

  @BeforeAll
  static void primeMessages() {
    ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
    source.setBasename("classpath:uiMessage");
    source.setUseCodeAsDefaultMessage(true);
    source.setFallbackToSystemLocale(false);
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
  }

  @AfterAll
  static void clearMessages() {
    MessageUtil.setMessageSourceAccessor(null);
  }

  private static String render(String template, Object status, boolean polling) {
    Map<String, Object> model = new HashMap<>();
    model.put("status", status);
    model.put("polling", polling);
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html).render(template + ".jte", model, output);
    return output.toString();
  }

  private static Object idle(String template) {
    return switch (template) {
      case "poe/htmx/buildGuideStatus" -> new PoeUpgradeGuide.Status(false, 0, 0, "", null, null);
      case "poe/htmx/buildRefineStatus" ->
          new PoeUpgradeGuide.RefineStatus(false, 0, 0, "", 0, 0, null, null, null);
      case "poe2/htmx/buildRefineStatus" ->
          new Poe2.RefineStatus(false, 0, 0, "", null, null, 0, null);
      default -> new Poe2.SimStatus(false, "", 0, 0, null, null, 0, false);
    };
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "poe/htmx/buildGuideStatus",
        "poe/htmx/buildRefineStatus",
        "poe2/htmx/buildRefineStatus",
        "poe2/htmx/simStatus"
      })
  void 폴링_중_끊기면_기다리거나_중단을_알린다(String template) {
    assertThat(render(template, null, true)).contains("data-job-reconnecting");
    assertThat(render(template, idle(template), true)).contains("data-job-interrupted");
    assertThat(render(template, null, false)).as("시작 응답은 그대로 연결 실패").doesNotContain("data-job-");
  }
}
