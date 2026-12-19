package net.luversof.api.stock.web.controller;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import net.luversof.api.stock.service.RetirementPlanService;
import net.luversof.api.stock.web.dto.RetirementPlanData;

/**
 * 은퇴 계획 입력값
 *
 * <p>생활비 · 저축 · 연금과 날짜가 정해진 큰돈. 계산은 화면이 최신 보유 자산으로 한다.
 */
@RestController
@RequestMapping("/api/retirementPlan")
public class RetirementPlanController {

  @Autowired private RetirementPlanService retirementPlanService;

  /**
   * 은퇴 계획 조회
   *
   * @param userId 사용자
   * @return 저장한 계획. 없으면 204
   */
  @GetMapping
  public ResponseEntity<RetirementPlanData> find(@RequestParam(required = false) UUID userId) {
    return retirementPlanService
        .find(userId)
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.noContent().build());
  }

  /**
   * 은퇴 계획 저장
   *
   * @param request 계획 전체(사건 목록 포함). 보낸 값으로 통째로 덮는다
   * @return 저장한 계획
   */
  @PostMapping
  public RetirementPlanData upsert(@RequestBody RetirementPlanData request) {
    return retirementPlanService.upsert(request);
  }
}
