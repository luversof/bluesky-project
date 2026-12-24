<%-- 화면을 옮기는 큰 탭 한 칸. .tabs.tabs-box 안에 나란히 둔다. --%>
@param String href
@param String label
@param boolean current = false
<a href="${href}" aria-current="${current ? "page" : null}" class="tab tab-lg flex-1 ${current ? "font-semibold tab-active !bg-primary !text-primary-content shadow-sm" : "text-base-content/60 hover:text-base-content"}">${label}</a>
