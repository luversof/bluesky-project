@param gg.jte.Content content
<%-- 좁은 화면(lg 미만)의 숫자 카드 열 배치. 그대로 두면 지금과 같다. --%>
@param String cols = "grid-cols-2 lg:grid-cols-4"
<%-- 좁은 화면에서도 카드 대신 처음부터 한 줄("라벨 값 · 라벨 값")로 편다. 가계부 화면은 모두 이것을 쓴다 - 휴대폰에서 카드가 2열로 쌓여 첫 화면 절반을 차지했다(2026-12-08, DensityConsistencyTest). --%>
@param boolean inline = false
<%-- 요약 줄(GLOSSARY.md). 상세 화면 머리의 핵심 수치 묶음 - 안에는 statCard 를 그대로 넣는다.
     상세 화면(body data-density="compact")의 PC 폭(lg 이상)에서는 카드 테두리 · 아이콘 · 큰 값을 걷어 한 줄("라벨 값 · 라벨 값")로 편다.
     좁은 화면과 대시보드에서는 지금의 숫자 카드 격자 그대로다(docs/design/gate-density.md). 대시보드는 이 틀을 쓰지 않는다. --%>
<div class="grid stat-card-grid stat-strip${inline ? " stat-strip-inline" : ""} gap-3 ${cols}">${content}</div>
