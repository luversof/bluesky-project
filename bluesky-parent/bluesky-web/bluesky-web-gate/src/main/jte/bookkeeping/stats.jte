@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage
@param StatsPage page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 분류별: 공통 기간의 분류별 비중(표가 기본 경로 - 줄을 누르면 소분류로, 차트는 같은 수치를 그림으로), 바로 앞 같은 길이 기간 대비,
     여러 달이면 분류 × 칸 표(어느 분류가 언제 늘었나). 한 통화씩 또는 기준통화 환산. 수입 · 지출 추이는 수입 · 지출 화면으로 옮겼다. --%>
!{ var book = page.book(); }
!{ var period = page.period(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.stats"); }
!{ String base = "/bookkeeping/" + book.id() + "/stats"; }
!{ String unitLabel = BookkeepingView.msg("bookkeeping.period.unit." + period.unit().name()); }
!{ var previous = period.previous(); }
!{ String[] heatClass = {"", "bg-primary/10", "bg-primary/20", "bg-primary/30", "bg-primary/45", "bg-primary/60"}; }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "stats",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = book.name(), description = title + " · " + period.label())

		@template.bookkeeping.fragments.periodBar(period = period, path = base, keep = new String[] {"currency", page.currency()}, current = Period.currentMonth(book.monthStartDay()))

		<div class="flex flex-wrap items-end gap-3 mb-4">
			@if(page.currencies().size() > 1)
				<form method="get" action="${base}" class="flex items-end gap-2">
					<input type="hidden" name="preset" value="${period.preset()}" />
					<input type="hidden" name="start" value="${period.start().toString()}" />
					<input type="hidden" name="end" value="${period.end().toString()}" />
					<input type="hidden" name="unit" value="${period.unit().name()}" />
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.currency")}</span>
						<select name="currency" class="select select-sm select-bordered">
							@for(var c : page.currencies())
								<option value="${c}" selected="${c.equals(page.currency())}">${c}</option>
							@endfor
							<option value="FX" selected="${page.converted()}">${BookkeepingView.msg("bookkeeping.stats.converted", page.book().baseCurrency())}</option>
						</select>
					</label>
					<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.stats.apply")}</button>
				</form>
			@endif
		</div>

		@if(page.fxMissing() != null && !page.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", page.fxMissing()))}</span></p>
		@endif

		<%-- 지출 · 수입을 함께: PC(xl)는 나란히, 좁으면 위아래. 넓은 화면에서 탭으로 나눌 까닭이 없다(사용자 요청 2026-12-01). --%>
		<div class="grid gap-6 xl:grid-cols-2 items-start mb-2">
			@for(var view : page.kinds())
				@template.bookkeeping.fragments.statsKind(page = page, view = view, base = base)
			@endfor
		</div>
		<p class="mb-6 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.stats.changeHelp", previous.label())}</p>

		@for(var view : page.kinds())
			@if(view.heat() != null && !view.slices().isEmpty())
				!{ var heat = view.heat(); }
				!{ String kindName = view.kind().name(); }
				!{ String heatTitle = BookkeepingView.msg("bookkeeping.stats.heat", unitLabel) + " · " + BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind." + kindName)) + (view.parent() == null ? "" : " · " + view.parent().name()); }
				<section aria-labelledby="bk-stats-heat-${kindName}" class="mb-6">
					<h2 data-page-section id="bk-stats-heat-${kindName}" class="text-base font-semibold mb-2">${heatTitle}</h2>
					@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
						<table class="table data-table text-xs" aria-labelledby="bk-stats-heat-${kindName}">
							<thead>
								<tr>
									<th scope="col" class="sticky left-0 bg-base-100">${BookkeepingView.msg("bookkeeping.field.category")}</th>
									@for(var c : heat.columns())
										<th scope="col" class="text-right whitespace-nowrap">${c}</th>
									@endfor
								</tr>
							</thead>
							<tbody>
								@for(var s : view.slices())
									<tr>
										<th scope="row" class="sticky left-0 bg-base-100 font-normal whitespace-nowrap">${s.name()}</th>
										!{ var cells = heat.row(s.categoryId()); }
										!{ boolean linkable = period.unit() == net.luversof.web.gate.bookkeeping.support.Period.Unit.MONTH && !s.ownOfParent(); }
										@for(int i = 0; i < cells.size(); i++)
											!{ var v = cells.get(i); }
											<td class="text-right whitespace-nowrap amount-value ${heatClass[heat.level(v)]}">
												@if(v.signum() == 0)
												@elseif(linkable)
													<%-- 월 칸 → 그 달 그 분류의 내역(대분류는 소분류까지 거른다) --%>
													<a class="hover:underline" href="${BookkeepingView.href(book.id(), java.time.YearMonth.parse(heat.columns().get(i)), "categoryId", s.categoryId().toString())}">${BookkeepingView.amount(v, page.displayCurrency())}</a>
												@else
													${BookkeepingView.amount(v, page.displayCurrency())}
												@endif
											</td>
										@endfor
									</tr>
								@endfor
							</tbody>
						</table>
					</div>`)
				</section>
			@endif
		@endfor

		@template.bookkeeping.fragments.charts()
	`
)
