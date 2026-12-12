@import io.github.luversof.boot.context.support.MessageUtil
<%-- 빈 상태(공용 emptyState 의 action)에서 기간을 넓히는 단추. 누르면 같은 화면의 기간 프리셋 '전체' 를 누른다(common.ts [data-empty-widen-range]) --%>
<button type="button" class="btn btn-sm btn-outline" data-empty-widen-range>${MessageUtil.getMessage("stock.empty.cta.widen.range")}</button>
