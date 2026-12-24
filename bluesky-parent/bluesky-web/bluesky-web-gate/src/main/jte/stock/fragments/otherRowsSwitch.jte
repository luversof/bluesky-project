@import io.github.luversof.boot.context.support.MessageUtil

<%-- 같은 카드의 미보유 줄(data-other-row)을 켜고 끈다. 숨기는 일은 main.css 가 한다 --%>
@param String key

<label class="label cursor-pointer gap-2 text-xs text-base-content/70"><input type="checkbox" class="toggle toggle-xs" data-persist-checked="${key}" data-other-rows-toggle>${MessageUtil.getMessage("stock.indexComparison.returns.others")}</label>
