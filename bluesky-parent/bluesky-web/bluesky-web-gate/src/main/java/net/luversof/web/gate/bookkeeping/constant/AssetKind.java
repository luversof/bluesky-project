package net.luversof.web.gate.bookkeeping.constant;

/** 자산 종류(api-bookkeeping 과 같은 이름). 화면은 이 순서로 묶어 보여 준다. */
public enum AssetKind {
  CASH,
  BANK,
  CREDIT_CARD,
  /** 체크카드: 잔액은 사용 누적(음수)이라 화면은 이번 달 사용액 · 연결 계좌를 보인다. */
  DEBIT_CARD,
  INVESTMENT,
  LOAN,
  ETC
}
