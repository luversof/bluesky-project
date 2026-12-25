@import net.luversof.web.gate.poe.dto.ArchetypeBenchmark
@import net.luversof.web.gate.poe.PoeText

<%-- poe.ninja 검색 사이드바 집계(패싯) 패널 — 필터 매칭 전체 모집단 기준 사용률(%).
     마스터리/룬크래프트/문신/무기 구성/판테온/아틀라스 패시브 등(사용자 요청 차원 전부). --%>
@param ArchetypeBenchmark bench = null
@param int rows = 5

@if(bench != null && bench.facets() != null && !bench.facets().isEmpty() && bench.facetTotal() > 0)
	!{
		boolean ko = PoeText.isKorean();
		// {패싯키, ko라벨, en라벨} — 사용자 요청 차원 우선 순서
		String[][] order = {
			{"masteries", "숙련", "Masteries"},
			{"runegrafts", "룬 접목", "Runegrafts"},
			{"tattoos", "문신", "Tattoos"},
			{"weaponmode", "무기 구성", "Weapons"},
			{"pantheon", "판테온", "Pantheon"},
			{"atlasskills", "아틀라스 패시브", "Atlas passives"},
			{"anointed", "성유", "Anoints"},
			{"secondascendancy", "혈맹", "Bloodline"},
			{"bandit", "도적", "Bandit"},
			{"keypassives", "핵심노드", "Keystones"},
			{"items", "장비", "Items"},
			{"shrinebeltbuffs", "성소 벨트", "Shrine belt"},
		};
	}
	<div class="space-y-1">
		<div class="flex items-baseline gap-2">
			<span class="text-xs font-semibold text-info">${ko ? "실빌드 구성 분포" : "Real-build loadout"}</span>
			<span class="text-2xs text-base-content/60">${ko ? "poe.ninja 전체 모집단" : "poe.ninja full population"} n=${String.format("%,d", bench.facetTotal())}</span>
		</div>
		<div class="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
			@for(String[] o : order)
				!{
					java.util.List<ArchetypeBenchmark.FacetEntry> list = bench.facets().get(o[0]);
					// "None"(혈맹 없음 등)과 0% 로 보일 항목은 신호가 아니라 소음 — 제외
					java.util.List<ArchetypeBenchmark.FacetEntry> shown = list == null ? null
						: list.stream().filter(e -> !"None".equals(e.name()) && Math.round(e.count() * 100.0 / bench.facetTotal()) > 0).limit(rows).toList();
				}
				@if(shown != null && !shown.isEmpty())
					<div class="rounded border border-base-200 bg-base-100 px-2 py-1.5 min-w-0">
						<div class="mb-1 text-2xs font-semibold text-base-content/60">${ko ? o[1] : o[2]}</div>
						@for(ArchetypeBenchmark.FacetEntry e : shown)
							<div class="flex items-baseline gap-2 text-2xs leading-5">
								<%-- title = 게임 원문 이름(한국어 화면에서 원문 확인 · 검색용 병기). data-poe-orig = 데이터 자리 표시(UI 문구 영어 탐침이 뺀다) --%>
								<span class="truncate text-base-content/70" title="${e.name()}" data-poe-orig>${PoeText.name(e.nameKo(), e.name())}</span>
								<span class="ml-auto shrink-0 font-mono text-base-content/60">${Math.round(e.count() * 100.0 / bench.facetTotal())}%</span>
							</div>
						@endfor
					</div>
				@endif
			@endfor
		</div>
	</div>
@endif
