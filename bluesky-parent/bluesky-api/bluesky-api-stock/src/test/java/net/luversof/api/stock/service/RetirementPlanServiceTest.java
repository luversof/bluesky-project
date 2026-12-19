package net.luversof.api.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import net.luversof.api.stock.domain.RetirementPlan;
import net.luversof.api.stock.domain.RetirementPlanEvent;
import net.luversof.api.stock.domain.RetirementPlanEvent.Kind;
import net.luversof.api.stock.repository.RetirementPlanRepository;
import net.luversof.api.stock.web.dto.RetirementPlanData;

/** 은퇴 계획 저장. 수치는 모두 지어낸 값. */
@ExtendWith(MockitoExtension.class)
class RetirementPlanServiceTest {

  private static final UUID USER = new UUID(0, 1);

  @Mock private RetirementPlanRepository repository;

  @InjectMocks private RetirementPlanService service;

  private static RetirementPlanData data(String spending, Integer untilAge, String eventAmount) {
    return new RetirementPlanData(
        USER,
        LocalDate.of(1970, 5, 20),
        3,
        untilAge,
        new BigDecimal(spending),
        null,
        null,
        null,
        null,
        65,
        null,
        null,
        null,
        null,
        null,
        List.of(
            new RetirementPlanEvent(
                LocalDate.of(2030, 1, 2), "a", Kind.OUT, new BigDecimal(eventAmount))));
  }

  @Test
  void 있는_줄을_고치고_사건을_통째로_바꾼다() {
    RetirementPlan row = new RetirementPlan();
    row.setId(new UUID(0, 9));
    row.getEvents()
        .add(new RetirementPlanEvent(LocalDate.of(2029, 1, 1), "old", Kind.IN, BigDecimal.ONE));
    when(repository.findByUserId(USER)).thenReturn(Optional.of(row));
    when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

    RetirementPlanData saved = service.upsert(data("100", 90, "7"));

    verify(repository).save(row);
    assertThat(saved.birthDate()).isEqualTo(LocalDate.of(1970, 5, 20));
    assertThat(saved.events()).extracting(RetirementPlanEvent::name).containsExactly("a");
  }

  @Test
  void 잘못된_값은_저장하지_않는다() {
    for (RetirementPlanData bad :
        List.of(data("-1", 90, "7"), data("100", 200, "7"), data("100", 90, "0"))) {
      assertThatThrownBy(() -> service.upsert(bad)).isInstanceOf(ResponseStatusException.class);
    }
    verify(repository, never()).save(any());
  }
}
