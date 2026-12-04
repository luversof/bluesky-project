package net.luversof.web.gate.bookkeeping.constant;

/** 자산 종류(api-bookkeeping 과 같은 이름). 화면은 이 순서로 묶어 보여 준다. */
public enum AssetKind {
  CASH,
  BANK,
  CREDIT_CARD,
  /** 체크카드: 잔액은 사용 누적(음수)이라 화면은 이번 달 사용액 · 연결 계좌를 보인다. */
  DEBIT_CARD,
  INVESTMENT,
  REAL_ESTATE,
  LOAN,
  ETC;

  /**
   * 자산 총액 · 순자산 · 자산 추이에 넣는지. 체크카드는 뺀다(2026-12-03 사용자 확인): 사용 누적을 빼면 이미 실제보다 작은 연결 계좌를 한 번 더 깎는다.
   */
  public boolean inNetWorth() {
    return this != DEBIT_CARD;
  }
}
