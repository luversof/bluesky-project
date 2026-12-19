package net.luversof.web.gate.util;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.util.NumberUtils;

/** 금액 · 수량 입력 칸(_components/ui/moneyInput)의 쉼표를 찍고 지운다. */
public final class MoneyInputUtil {

  private static final Pattern NUMBER = Pattern.compile("(-?)(\\d+)(\\.\\d+)?");

  private MoneyInputUtil() {}

  /** 칸에 보일 글자. 숫자가 아닌 글자(잘못 넣어 되돌아온 값)는 그대로 둔다. */
  public static String format(Object value) {
    if (value == null) {
      return "";
    }
    String text =
        value instanceof BigDecimal number
            ? number.stripTrailingZeros().toPlainString()
            : value.toString();
    Matcher matcher = NUMBER.matcher(text);
    if (!matcher.matches()) {
      return text;
    }
    String grouped = matcher.group(2).replaceAll("(?<=\\d)(?=(?:\\d{3})+$)", ",");
    return matcher.group(1) + grouped + (matcher.group(3) == null ? "" : matcher.group(3));
  }

  /** 쉼표가 있는 숫자를 읽는다. 비었으면 null. */
  public static <T extends Number> T parse(String text, Class<T> type) {
    String plain = text.replace(",", "").strip();
    return plain.isEmpty() ? null : NumberUtils.parseNumber(plain, type);
  }
}
