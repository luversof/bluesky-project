@import java.util.List
@import java.util.UUID
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary
@param List<BookSummary> books
@param List<String> currencies
@param UUID current = null

<%-- 가계부 목록과 새 가계부(설정의 가계부 목록 탭 · 가계부가 하나도 없을 때의 첫 화면). 카드를 누르면 그 가계부의 내역. --%>
@if(!books.isEmpty())
	<ul class="grid gap-3 sm:grid-cols-2 mb-6">
		@for(var s : books)
			<li>
				<%-- 카드 전체가 링크: 제목 링크의 ::after 가 카드를 덮는다(공용 card 는 div 라 a 로 감쌀 수 없다) --%>
				@template._components.card(cssClass = "relative hover:bg-base-200 transition-colors", bodyClass = "p-4", body = @`
					<h2 class="card-title text-base wrap-anywhere"><a href="/bookkeeping/${s.book().id().toString()}" class="after:absolute after:inset-0" aria-current="${s.book().id().equals(current) ? "page" : null}">${s.book().name()}</a>@if(s.book().id().equals(current))<span class="badge badge-sm badge-primary">${BookkeepingView.msg("bookkeeping.books.current")}</span>@endif</h2>
					<p class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.role." + s.role().name())} · ${s.book().baseCurrency()}</p>
				`)
			</li>
		@endfor
	</ul>
@endif

@template._components.card(title = BookkeepingView.msg("bookkeeping.create.title"), bodyClass = "p-4", cssClass = "", body = @`
	<form method="post" action="/bookkeeping" class="grid gap-3 sm:grid-cols-3 items-end">
		<label class="form-control w-full">
			<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.bookName")}</span>
			<input type="text" name="name" required maxlength="100" class="input input-bordered input-sm w-full" />
		</label>
		<label class="form-control w-full">
			<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.baseCurrency")}</span>
			<select name="baseCurrency" class="select select-bordered select-sm w-full">
				@for(var c : currencies)
					<option value="${c}">${c}</option>
				@endfor
			</select>
		</label>
		<label class="form-control w-full">
			<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.monthStartDay")}</span>
			<select name="monthStartDay" class="select select-bordered select-sm w-full">
				@for(int d = 1; d <= 28; d++)
					<option value="${d}">${BookkeepingView.msg("bookkeeping.field.monthStartDay.option", d)}</option>
				@endfor
			</select>
		</label>
		<div class="sm:col-span-3">
			<button type="submit" class="btn btn-primary">${BookkeepingView.msg("bookkeeping.create.submit")}</button>
		</div>
	</form>
`)
