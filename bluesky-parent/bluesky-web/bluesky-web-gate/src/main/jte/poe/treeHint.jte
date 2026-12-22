@import io.github.luversof.boot.context.support.MessageUtil
@param boolean menu = true
<%-- 트리 조작 안내 - 터치 기기에는 휠 · 마우스가 없어 손가락 조작을 적는다(tree.ts 의 핀치 · 탭 · 길게 누르기) --%>
<span class="pointer-coarse:hidden">${MessageUtil.getMessage("poe.tree.hint")}</span>
<span class="hidden pointer-coarse:inline">${MessageUtil.getMessage("poe.tree.hint.touch")}@if(menu) ${MessageUtil.getMessage("poe.tree.hint.touch.menu")}@endif</span>
