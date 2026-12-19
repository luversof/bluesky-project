package net.luversof.web.gate.stock.httpexchange;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

import net.luversof.web.gate.stock.dto.request.RetirementPlanForm;

/** 은퇴 계획 입력값. */
@HttpExchange(
    url = "/api/retirementPlan",
    contentType = MediaType.APPLICATION_JSON_VALUE,
    accept = MediaType.APPLICATION_JSON_VALUE)
public interface RetirementPlanClient {

  /** 저장한 계획이 없으면 null(204). */
  @GetExchange
  RetirementPlanForm find(@RequestParam UUID userId);

  @PostExchange
  void save(@RequestBody RetirementPlanForm plan);
}
