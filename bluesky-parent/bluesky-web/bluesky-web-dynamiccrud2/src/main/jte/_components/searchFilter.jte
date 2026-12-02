<%-- 메뉴 검색 설정으로 만든 검색칸 하나. 범위는 부터 ~ 까지 두 칸(f.결과이름 · f.결과이름.to).
     셀렉트 목록(options)은 검색 설정의 고르기 방식(값 목록 · DB 값 전체)에서 온다. DB 값이 너무 많으면 입력칸 + 안내 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import net.luversof.web.dynamiccrud2.domain.SearchOperator
@import net.luversof.web.dynamiccrud2.menu.service.MenuPageService.FilterField

@param FilterField field
@param int index

!{var id = "f-" + index;}
<%-- 검색 방식은 제목에 붙이지 않고 입력칸 안 오른쪽 흐린 태그로(제목과 같은 모양이라 둘 다 제목처럼 읽혔다, 사용자 결정 12-01).
     셀렉트(고른 값 그대로 찾는다) · 날짜(달력 아이콘과 겹친다) · 범위(~ 두 칸)는 태그를 두지 않는다 --%>
!{var tagged = field.operator() != SearchOperator.RANGE && field.options().isEmpty()
	&& (field.inputType() == null || field.inputType() == net.luversof.web.dynamiccrud2.domain.InputType.TEXT || field.inputType() == net.luversof.web.dynamiccrud2.domain.InputType.TEXTAREA
		|| field.inputType() == net.luversof.web.dynamiccrud2.domain.InputType.NUMBER);}

@template._components.field(label = field.header(), forId = id, required = field.required(), hint = field.tooMany() ? t("menu.search.tooMany") : null, inline = true, content = @`
	@if(field.operator() == SearchOperator.RANGE)
		<div class="flex items-center gap-1">
			@template._components.typedInput(id = id, name = "f." + field.label(), value = field.value(), inputType = field.inputType(), small = true, options = field.options(), placeholder = field.placeholder())
			<span class="hint" aria-hidden="true">~</span>
			@template._components.typedInput(id = id + "-to", name = "f." + field.label() + ".to", value = field.valueTo(), inputType = field.inputType(), small = true, options = field.options(), placeholder = field.placeholder())
		</div>
	@elseif(tagged)
		<span class="search-op">
			@template._components.typedInput(id = id, name = "f." + field.label(), value = field.value(), inputType = field.inputType(), small = true, options = field.options(), placeholder = field.placeholder(), required = field.required())
			<span class="search-op-tag" title="${field.operator().title()}">${t("search.op.short." + field.operator().name())}<span class="sr-only"> (${field.operator().title()})</span></span>
		</span>
	@else
		@template._components.typedInput(id = id, name = "f." + field.label(), value = field.value(), inputType = field.inputType(), small = true, options = field.options(), placeholder = field.placeholder(), required = field.required())
	@endif
`)
