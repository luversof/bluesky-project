@import net.luversof.web.gate.util.CspNonceHolder
<%-- 바로 앞 도구 줄(details.poe-tools)을 넓은 화면에서 그리기 전에 편다. common.ts 가 나중에 펴면 그 아래 트리가 밀려
     화면이 흔들렸다(CLS 0.31). details 바로 뒤에 둔다. --%>
<script nonce="${CspNonceHolder.getNonce()}">document.currentScript.previousElementSibling.open = matchMedia("(min-width: 640px)").matches;</script>
