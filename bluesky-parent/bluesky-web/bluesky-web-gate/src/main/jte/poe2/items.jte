@import java.util.List
@import net.luversof.web.gate.poe2.dto.Poe2
@import net.luversof.web.gate.poe2.Poe2View
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param Poe2.Meta meta = null
@param List<Poe2.ItemClass> classes = java.util.List.of()
@param String initialQ = ""
@param String activeClass = "all"

!{
	String pageTitle = MessageUtil.getMessage("poe2.items.title");
	java.nio.charset.Charset utf8 = java.nio.charset.StandardCharsets.UTF_8;
	String initialUrl = "/poe2/htmx/items?q=" + java.net.URLEncoder.encode(initialQ, utf8) + "&itemClass=" + java.net.URLEncoder.encode(activeClass, utf8);
}

@template._layout.poeLayout(
	title = pageTitle,
	ctx = ctx,
	menu = "poe2",
	contentPoe = @`
		<div class="space-y-4">
			@template.poe2.header(title = pageTitle, meta = meta)
			@template.poe.itemTabs(activeTab = "items", base = "/poe2")
			@template._components.card(cssClass = "", bodyClass = "p-3 space-y-2 block", body = @`
				<form id="poe2ItemFilter" class="flex flex-wrap gap-2 items-center"
				      hx-get="/poe2/htmx/items" hx-target="#poe2ItemList" hx-swap="innerHTML"
				      hx-trigger="input changed delay:300ms, change" data-url-sync="true">
					<input type="search" name="q" value="${initialQ}" autofocus class="input input-sm input-bordered w-full sm:w-72"
					       placeholder="${MessageUtil.getMessage("poe.items.search.placeholder")}" aria-label="${MessageUtil.getMessage("poe.items.search.placeholder")}" autocomplete="off">
					<input type="hidden" name="itemClass" value="${activeClass}">
					<input type="hidden" name="attr" value="all">
				</form>
				@template.poe2.classChips(classes = classes, target = "#poe2ItemFilter", activeClass = activeClass)
				@template.poe.defenceChips(formId = "poe2ItemFilter", armourClasses = Poe2View.ARMOUR_CLASSES)
			`)
			<div id="poe2ItemList" hx-get="${initialUrl}" hx-trigger="load" hx-swap="innerHTML">
				<div class="flex justify-center p-10"><span class="loading loading-spinner loading-lg text-primary"></span></div>
			</div>
			<script src="/js/poe/filterUrl.js" defer></script>
			<script src="/js/poe/defenceChips.js" defer></script>
		</div>
	`
)
