@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.CsvImport
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingImportController.ImportPage
@import net.luversof.web.gate.view.PageContext
@param ImportPage page
@param String error = null
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

<%-- CSV 가져오기: 올리기 → 미리보기(오류가 있으면 넣기를 막는다) → 넣기. 형식은 내보내기와 같다. CSV 글자는 숨은 칸으로 다시 보낸다. --%>
!{ var book = page.book(); }
!{ String title = BookkeepingView.msg("bookkeeping.import.title"); }
!{ String base = "/bookkeeping/" + book.id() + "/import"; }
!{ var result = page.result(); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "settings",
	ctx = ctx,
	content = @`
		<%-- 폼 화면: 화면 폭 전부면 입력칸과 문장이 너무 길어진다 --%>
		<div class="max-w-4xl">
			@template._components.pageHeader(title = BookkeepingView.msg("bookkeeping.title.settings"))
			@template.bookkeeping.fragments.settingsTabs(bookId = book.id(), active = "data", sub = "csv")
			@if(error != null)
				@template._components.alert(message = error)
			@endif
			@if(page.done() != null)
				@template._components.alert(tone = "success", content = @`<span>${BookkeepingView.msg("bookkeeping.import.done", page.done())}</span> <a href="/bookkeeping/${book.id().toString()}" class="link">${BookkeepingView.msg("bookkeeping.import.toMonth")}</a>`)
			@endif

			@template._components.card(cssClass = "mb-6", bodyClass = "p-4", body = @`<section aria-labelledby="bk-import-upload">
				<h2 id="bk-import-upload" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.import.upload")}</h2>
				<p class="text-sm text-base-content/70 mb-3">${BookkeepingView.msg("bookkeeping.import.help", CsvImport.MAX_ROWS)}</p>
				<form method="post" action="${base}" enctype="multipart/form-data" class="flex flex-wrap items-end gap-3">
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.import.file")}</span>
						<input type="file" name="file" accept=".csv,text/csv" required class="text-sm file:mr-3 file:rounded-field file:border-0 file:bg-base-200 file:px-3 file:py-1.5 file:text-sm file:cursor-pointer hover:file:bg-base-300" />
					</label>
					<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.import.preview")}</button>
				</form>
			</section>`)

			@if(result != null)
				<section aria-labelledby="bk-import-preview" class="mb-6">
					<h2 id="bk-import-preview" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.import.previewTitle")}</h2>
					@if(result.fileError() != null)
						@template._components.alert(message = result.fileError())
					@else
						<p class="text-sm mb-3">${BookkeepingView.msg("bookkeeping.import.counts", result.rows().size(), result.errors().size())}</p>
						@if(!result.errors().isEmpty())
							@template._components.alert(message = BookkeepingView.msg("bookkeeping.import.fixErrors"), tone = "warning", cssClass = "mb-3")
							@template._components.card(cssClass = "mb-4", bodyClass = "p-0 gap-0", body = @`<ul class="divide-y divide-base-200 text-sm">
								@for(var e : result.errors().subList(0, Math.min(result.errors().size(), 50)))
									<li class="px-3 py-2"><span class="font-semibold">${BookkeepingView.msg("bookkeeping.import.line", e.line())}</span> ${e.message()}</li>
								@endfor
							</ul>`)
						@endif
						@if(!result.rows().isEmpty())
							@template._components.card(cssClass = "mb-4", bodyClass = "p-0 gap-0", body = @`<ul class="divide-y divide-base-200 text-sm">
								@for(var r : result.rows().subList(0, Math.min(result.rows().size(), 20)))
									<li class="px-3 py-2"><span class="text-base-content/60">${BookkeepingView.msg("bookkeeping.import.line", r.line())}</span> <span class="amount-value">${r.summary()}</span></li>
								@endfor
							</ul>`)
							@if(result.rows().size() > 20)
								<p class="text-xs text-base-content/60 mb-3">${BookkeepingView.msg("bookkeeping.import.more", result.rows().size() - 20)}</p>
							@endif
						@endif
						@if(result.importable())
							@if(page.duplicates() > 0)
								@template._components.alert(message = BookkeepingView.msg("bookkeeping.import.duplicates", page.duplicates()), tone = "warning", cssClass = "mb-3")
							@endif
							<form method="post" action="${base}/confirm">
								<textarea name="csv" hidden>${page.csv()}</textarea>
								<button type="submit" class="btn btn-primary">${BookkeepingView.msg("bookkeeping.import.confirm", result.rows().size())}</button>
							</form>
						@endif
					@endif
				</section>
			@endif

			<%-- 데이터 묶음(가져오기 · 동기화 · 내보내기, docs/design/bookkeeping-ui-v3.md): 설정의 데이터 탭 --%>
			!{ var today = java.time.LocalDate.now(); }
			@template._components.card(cssClass = "mb-6", bodyClass = "p-4", body = @`<section aria-labelledby="bk-import-export">
				<h2 id="bk-import-export" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.export.title")}</h2>
				<form method="get" action="/bookkeeping/${book.id().toString()}/export.csv" class="flex flex-wrap items-end gap-3">
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.export.from")}</span>
						<input type="date" name="from" value="${today.withDayOfYear(1).toString()}" required class="input input-sm input-bordered" />
					</label>
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.export.to")}</span>
						<input type="date" name="to" value="${today.toString()}" required class="input input-sm input-bordered" />
					</label>
					<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.export.submit")}</button>
				</form>
			</section>`)
		</div>
	`
)
