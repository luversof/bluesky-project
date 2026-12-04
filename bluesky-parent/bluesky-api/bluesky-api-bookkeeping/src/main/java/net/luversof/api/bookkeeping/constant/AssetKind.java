package net.luversof.api.bookkeeping.constant;

/** 자산 종류. */
public enum AssetKind {
  CASH,
  BANK,
  /** 사용액이 쌓여 잔액이 음수(부채)가 되고, 결제는 은행 → 카드 이체. */
  CREDIT_CARD,
  /**
   * 체크카드(2026-12-03). 쓰면 연결 계좌(linkedAssetId)에서 바로 나가는 돈이라 대금 · 할부가 없다. 편한가계부처럼 사용 내역을 카드 자산에 적으면
   * 잔액이 사용 누적(음수)이 된다 - 화면은 잔액 대신 이번 달 사용액을 보이고, 순자산은 이 음수를 그대로 더한다(연결 계좌 잔액에는 카드 사용이 빠져 있지 않아서).
   */
  DEBIT_CARD,
  INVESTMENT,
  /** 부동산(2026-12-05). 계산은 투자 · 기타와 같고 화면에서 따로 묶는다. */
  REAL_ESTATE,
  LOAN,
  ETC
}
