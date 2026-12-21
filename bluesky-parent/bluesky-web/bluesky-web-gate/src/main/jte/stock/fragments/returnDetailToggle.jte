@import io.github.luversof.boot.context.support.MessageUtil
<%-- 수익률 표에서 시세 · 배당 · 재투자 줄을 보이고 숨긴다. common.ts applyRowDetail 이 같은 화면의 표를 모두 맞추고 고른 값을 기억한다 --%>
<label class="label cursor-pointer gap-2 text-xs text-base-content/70"><input type="checkbox" class="toggle toggle-xs" data-row-detail-toggle checked>${MessageUtil.getMessage("stock.indexComparison.row.detail")}</label>
