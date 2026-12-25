@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book
@import net.luversof.web.gate.view.PageContext
@import net.luversof.web.gate.util.CspNonceHolder
@param Book book
@param java.time.LocalDate lastDate = null
@param java.util.List<net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.MmbakSync> history = java.util.List.of()
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

<%-- 편한가계부 백업 동기화: 파일 고르기 → 미리보기(dryRun) → 결과 → 반영. 반영 단추는 미리보기 결과 끝에 있고(mmbakResult) 이 폼의 같은 파일을 다시 보낸다. --%>
!{ String title = BookkeepingView.msg("bookkeeping.mmbak.title"); }
!{ String base = "/bookkeeping/" + book.id() + "/import/mmbak"; }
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
			@template.bookkeeping.fragments.settingsTabs(bookId = book.id(), active = "data", sub = "mmbak")

			@template._components.card(cssClass = "mb-6", bodyClass = "p-4", body = @`<section aria-labelledby="bk-mmbak-upload">
				<h2 id="bk-mmbak-upload" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.import.upload")}</h2>
				<p class="text-sm text-base-content/70 mb-3">${BookkeepingView.msg("bookkeeping.mmbak.help")}</p>
				@template.bookkeeping.fragments.mmbakLastDate(lastDate = lastDate)
				<form id="bk-mmbak-form" hx-encoding="multipart/form-data" hx-target="#bk-mmbak-result" hx-swap="innerHTML" hx-indicator="#bk-mmbak-loading" class="flex flex-wrap items-end gap-3">
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.mmbak.file")}</span>
						<input type="file" name="file" accept=".mmbak" required class="text-sm file:mr-3 file:rounded-field file:border-0 file:bg-base-200 file:px-3 file:py-1.5 file:text-sm file:cursor-pointer hover:file:bg-base-300" />
					</label>
					<button type="button" class="btn btn-sm" hx-post="${base}" hx-vals='{"dryRun": "true"}'>${BookkeepingView.msg("bookkeeping.import.preview")}</button>
					<span id="bk-mmbak-loading" class="htmx-indicator">@template._components.ui.spinner(size = "sm")</span>
				</form>
			</section>`)

			<section aria-labelledby="bk-mmbak-preview" aria-live="polite">
				<h2 id="bk-mmbak-preview" class="sr-only">${BookkeepingView.msg("bookkeeping.import.previewTitle")}</h2>
				<div id="bk-mmbak-result" class="scroll-mt-20"></div>
			</section>
			@template.bookkeeping.fragments.mmbakHistory(history = history)
			<%-- 파일을 바꾸면 앞 파일의 미리보기와 반영 단추를 지운다 --%>
			<script nonce="${CspNonceHolder.getNonce()}">
				document.querySelector('#bk-mmbak-form [name=file]').addEventListener('change', () => document.getElementById('bk-mmbak-result').replaceChildren());
			</script>
		</div>
	`
)
