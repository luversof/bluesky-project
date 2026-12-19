package net.luversof.web.gate.stock.controller;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.stock.dto.request.RetirementPlanForm;
import net.luversof.web.gate.stock.httpexchange.RetirementPlanClient;
import net.luversof.web.gate.stock.support.StockViewSupport;

/** 시뮬레이터 "은퇴 계획" 탭의 저장. 화면은 {@link StockViewController} 가 그린다. */
@Controller
@RequestMapping(value = "/stock/simulator", produces = MediaType.TEXT_HTML_VALUE)
public class StockRetirementPlanController {

  private static final Logger log = LoggerFactory.getLogger(StockRetirementPlanController.class);

  @Autowired private RetirementPlanClient retirementPlanClient;

  @PostMapping("/retirement")
  public String save(
      HttpServletRequest request,
      RedirectAttributes redirectAttributes,
      @ModelAttribute RetirementPlanForm form) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    UUID userId = UserUtil.getUserId();
    form.setUserId(userId);
    form.setEvents(filledEvents(form.getEvents()));
    try {
      retirementPlanClient.save(form);
      redirectAttributes.addFlashAttribute("retirementResult", "saved");
    } catch (RuntimeException e) {
      log.warn("retirement plan save failed", e);
      redirectAttributes.addFlashAttribute("retirementResult", "save-failed");
      // 적던 값을 잃지 않게 다음 화면에 다시 채운다.
      redirectAttributes.addFlashAttribute("retirementDraft", form);
    }
    return "redirect:/stock/simulator?tab=retirement";
  }

  /** 금액을 비운 줄은 뺀다(새 줄 자리 · 지운 줄). 날짜 순으로 저장한다. */
  static List<RetirementPlanForm.Event> filledEvents(List<RetirementPlanForm.Event> events) {
    return events == null
        ? List.of()
        : events.stream()
            .filter(event -> event != null && event.getAmount() != null)
            .sorted(
                Comparator.comparing(
                    RetirementPlanForm.Event::getEventDate,
                    Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
  }
}
