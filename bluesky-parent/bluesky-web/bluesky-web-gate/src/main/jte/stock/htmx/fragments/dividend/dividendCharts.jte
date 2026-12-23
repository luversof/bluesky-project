@import io.github.luversof.boot.context.support.MessageUtil

	<%-- Row 2: Charts --%>
	<div class="flex flex-wrap gap-4 mb-4">

		@template.stock.htmx.fragments.components.doughnutShell(
			title = MessageUtil.getMessage("stock.chart.title.weight.analysis"),
			canvasId = "donutChart",
			legendId = "donutLegend",
			titleId = null,
			choice = "dividendDonut",
			redraw = "switchDonut",
			metricTabs = false
		)

		@template.stock.htmx.fragments.components.barShell(title = MessageUtil.getMessage("stock.dividend.chart.title.monthly.simple"), canvasId = "monthlyBarChart")

	</div>
