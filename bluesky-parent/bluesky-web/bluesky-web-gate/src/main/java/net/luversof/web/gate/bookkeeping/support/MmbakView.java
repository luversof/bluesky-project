package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.EntryLine;

/** 편한가계부 동기화 결과의 내역 줄 문구. */
public final class MmbakView {

  private MmbakView() {}

  /** "식비 · 점심 · 현금", 이체는 "은행 → 현금 · 내용". */
  public static String title(EntryLine line) {
    var parts =
        line.toAsset() != null
            ? Stream.of(line.asset() + " → " + line.toAsset(), line.content())
            : Stream.of(line.category(), line.content(), line.asset());
    return parts.filter(p -> p != null && !p.isBlank()).collect(Collectors.joining(" · "));
  }

  /** 달라진 칸만 "금액: 1,500 → 1,800". */
  public static List<String> diff(EntryLine before, EntryLine after) {
    var result = new ArrayList<String>();
    add(result, "type", type(before), type(after));
    add(result, "date", when(before), when(after));
    var amount = amount(before.amount());
    var newAmount = amount(after.amount());
    add(result, "amount", amount, newAmount);
    // 이체의 받은 금액은 원화끼리면 금액과 같다 - 같은 변화를 두 번 적지 않는다
    var to = before.toAmount() == null ? null : amount(before.toAmount());
    var newTo = after.toAmount() == null ? null : amount(after.toAmount());
    if (!(Objects.equals(to, amount) && Objects.equals(newTo, newAmount))) {
      add(result, "toAmount", to, newTo);
    }
    add(result, "category", before.category(), after.category());
    add(result, "asset", before.asset(), after.asset());
    add(result, "asset.to", before.toAsset(), after.toAsset());
    add(result, "content", before.content(), after.content());
    add(result, "memo", before.memo(), after.memo());
    add(result, "installment", months(before), months(after));
    return result;
  }

  /** 편한가계부 원본은 원화뿐이다(MmbakImportService.CURRENCY). */
  public static String amount(BigDecimal value) {
    return BookkeepingView.amount(value, "KRW");
  }

  private static void add(List<String> result, String field, String before, String after) {
    if (!Objects.equals(before, after)) {
      result.add(
          BookkeepingView.msg("bookkeeping.field." + field)
              + ": "
              + shown(before)
              + " → "
              + shown(after));
    }
  }

  private static String shown(String value) {
    return value == null || value.isBlank()
        ? BookkeepingView.msg("bookkeeping.mmbak.change.empty")
        : value;
  }

  private static String type(EntryLine line) {
    return BookkeepingView.msg("bookkeeping.type." + line.type().name());
  }

  private static String when(EntryLine line) {
    return line.entryTime() == null
        ? line.entryDate().toString()
        : line.entryDate() + " " + line.entryTime();
  }

  private static String months(EntryLine line) {
    return line.installmentMonths() == null
        ? null
        : BookkeepingView.msg("bookkeeping.field.installment.months", line.installmentMonths());
  }
}
