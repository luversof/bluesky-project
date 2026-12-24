package net.luversof.web.gate.stock.util;

import java.util.List;
import java.util.stream.Collectors;

import io.github.luversof.boot.context.support.MessageUtil;

/** 종목 태그를 화면에 적는 말. 사용자가 붙인 태그는 그대로, 앱이 쓰는 표식(시황 분석 대상 analysis)만 우리말로 바꾼다. */
public final class StockTagLabelUtil {

  private StockTagLabelUtil() {}

  public static String label(String tag) {
    return "analysis".equals(tag) ? MessageUtil.getMessage("stock.filter.tag.analysis") : tag;
  }

  public static String join(List<String> tags) {
    return tags.stream().map(StockTagLabelUtil::label).collect(Collectors.joining(", "));
  }
}
