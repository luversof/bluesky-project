@import net.luversof.web.gate.bookkeeping.constant.BookRole
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page

<%-- 멤버 · 초대. 초대 링크는 1회용 · 7일 만료이고, 만든 직후 한 번만 보인다. OWNER 는 나갈 수 없다(가계부 삭제만). --%>
!{ String base = "/bookkeeping/" + page.book().id() + "/settings"; }
<section aria-labelledby="bk-set-members" class="mb-6">
	<h2 data-page-section id="bk-set-members" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.settings.members")}</h2>
	@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<ul class="divide-y divide-base-200">
		@for(var m : page.members())
			<li class="flex flex-wrap items-center gap-2 px-3 py-2">
				<span class="min-w-0 flex-1 text-sm wrap-anywhere">${m.name()}
					@if(m.me())<span class="text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.settings.member.me")}</span>@endif
				</span>
				<span class="badge badge-sm">${BookkeepingView.msg("bookkeeping.role." + m.role().name())}</span>
				@if(m.role() != BookRole.OWNER && (m.me() || page.owner()))
					<form method="post" action="${base}/members/${m.userId().toString()}/remove" class="contents" data-confirm="${BookkeepingView.msg(m.me() ? "bookkeeping.settings.member.leave.confirm" : "bookkeeping.settings.member.remove.confirm", m.name())}">
						<button type="submit" class="btn btn-xs btn-ghost text-error">${BookkeepingView.msg(m.me() ? "bookkeeping.settings.member.leave" : "bookkeeping.settings.member.remove")}</button>
					</form>
				@endif
				@if(page.owner() && m.role() != BookRole.OWNER)
					<details class="w-full">
						<summary class="tap-target-24 cursor-pointer text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.settings.member.makeOwner")}</summary>
						<form method="post" action="${base}/members/${m.userId().toString()}/owner" class="mt-2 flex flex-wrap items-center gap-3">
							<label class="flex items-center gap-2 text-sm">
								<input type="checkbox" name="confirm" value="1" required class="checkbox checkbox-sm" />
								${BookkeepingView.msg("bookkeeping.settings.member.makeOwner.confirm", m.name())}
							</label>
							<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.settings.member.makeOwner.submit")}</button>
						</form>
					</details>
				@endif
			</li>
		@endfor
	</ul>`)
	@if(page.owner())
		@template._components.card(cssClass = "mt-3", bodyClass = "p-3", body = @`<div>
			<form method="post" action="${base}/invites">
				<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.settings.invite.create")}</button>
			</form>
			@if(page.inviteUrl() != null)
				<label class="form-control mt-3">
					<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.invite.link")}</span>
					<input type="text" readonly value="${page.inviteUrl()}" class="input input-sm input-bordered w-full font-mono" />
				</label>
			@endif
			<p class="text-xs text-base-content/60 mt-2">${BookkeepingView.msg("bookkeeping.settings.invite.hint")}</p>
		</div>`)
	@endif
</section>
