package net.luversof.api.stock.service;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.repository.TradeQuery;
import net.luversof.api.stock.repository.TradeRepository;

/** 거래 조회. 매도의 실현손익은 저장된 값이 아니라 계좌별 평균 단가로 센 값이다({@link AccountRealizedProfit}). */
@Service
@Transactional(transactionManager = "stockTransactionManager")
public class TradeService {

  @Autowired private TradeRepository tradeRepository;

  @Autowired private TradeQuery tradeQuery;

  public List<Trade> findByAccountId(UUID accountId) {
    return AccountRealizedProfit.apply(tradeRepository.findByAccountId(accountId));
  }

  /** 사용자의 모든 거래(계좌 조인). */
  public List<Trade> findByUserId(UUID userId) {
    return AccountRealizedProfit.apply(tradeQuery.findByUserId(userId));
  }

  public List<Trade> findByAccountIdIn(List<UUID> accountIdList) {
    return AccountRealizedProfit.apply(tradeQuery.findByAccountIdIn(accountIdList));
  }

  public List<Trade> findByAccountIdInAndStockItemIdIn(
      List<UUID> accountIdList, List<UUID> stockItemIdList) {
    return AccountRealizedProfit.apply(
        tradeRepository.findByAccountIdInAndStockItemIdIn(accountIdList, stockItemIdList));
  }
}
