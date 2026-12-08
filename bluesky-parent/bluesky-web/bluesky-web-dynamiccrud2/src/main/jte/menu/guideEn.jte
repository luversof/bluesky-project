<%-- Guide body (English). Same structure and ids as guideKo - keep both in step. setup: as guideKo --%>
@param boolean setup
<div data-guide-tabs>
	@if(setup)
	<div class="tabs tabs-box w-fit mb-4" role="tablist" aria-label="Guide">
		<button type="button" class="tab" role="tab" aria-selected="true" aria-controls="setup">Setup (admin)</button>
		<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use-screen">Use screen</button>
	</div>

	<div id="setup" role="tabpanel" aria-label="Setup (admin)">
		<section id="structure">
	<h2>Structure</h2>
			<p>Turns one DB table into list, search, insert, update and delete screens. Screens are grouped in three levels.</p>
	<ul>
				<li><b>Project</b> › <b>Main menu</b> › <b>Menu</b>. The use screen address is <code>/project/main-menu/menu</code> (each address name).</li>
		<li>A <b>menu</b> has one base table, one <b>read query</b> for the list, and as many <b>insert, update and delete queries</b> as needed.</li>
				<li>How table columns look (label, input type, value list and so on) is set in <b>Table fields</b> and shared by menus on the same table.</li>
	</ul>
			<p class="hint">Build in the order of the steps below, starting from <b>Admin</b> at the top.</p>
		</section>

		<div data-guide-tabs>
			<div class="tabs tabs-box w-fit guide-subtabs" role="tablist" aria-label="Setup steps">
				<button type="button" class="tab" role="tab" aria-selected="true" aria-controls="start">1. Projects and menus</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="query">2. Read query and search</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="edit">3. Insert, update, delete</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="fields">4. Table fields</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="manage">History, net copy, JSON</button>
			</div>

			<div id="start" role="tabpanel" aria-label="1. Projects and menus">
				<section>
					<h2>1. Projects and menus</h2>
	<ol>
						<li><b>Admin</b> at the top → <b>+ Add project</b> at the bottom of the project list (name and address name).</li>
						<li>Pick the project and <b>+ Add main menu</b>.</li>
						<li>Under the main menu, <b>+ Add menu</b>: pick a connection and a table, and the read query and fields are created.</li>
						<li>Click the menu name to open menu settings (next step). The address next to the title opens the use screen.</li>
	</ol>
					<p class="hint">The <b>?</b> next to each add box explains what to enter. Address names use lowercase letters, digits and -. Changing one breaks the old address.</p>
					<p class="hint">With many main menus, collapse them with the chevron before the name, or all at once with the button before the project name (remembered in this browser). Drag ⠿ to reorder. Drag the right edge of the project list to resize it (remembered in this browser, double-click to reset).</p>
				</section>
				<section id="access">
					<h2>Access</h2>
					<ul>
						<li><b>Authority</b> (menu): one role (e.g. <code>ROLE_ADMIN</code>). Empty means <code>ROLE_USER</code>.</li>
						<li><b>Run authority</b> (per query): empty means the menu authority.</li>
						<li>Roles: <code>ROLE_MASTER</code> &gt; <code>ROLE_ADMIN</code> &gt; <code>ROLE_USER</code>, a higher role includes the lower ones. Admin screens need <code>ROLE_ADMIN</code> or higher.</li>
					</ul>
				</section>
				<section>
					<h2>Hiding, copying and moving menus</h2>
					<ul>
						<li><b>Hide</b> (eye icon): a hidden menu leaves the menu list and its address stops opening. Hiding a project or main menu hides the menus under it too.</li>
						<li><b>Copy menu</b> (the copy icon on a menu row in project admin): copies queries and search settings as a hidden menu. Show it after editing.</li>
						<li><b>Move menu</b>: drag ⠿ on a menu row and drop it under another main menu of the same project to move it there. It is blocked, with the reason, when that main menu already has a menu with the same address name. The use screen address becomes <code>/project/new main menu/menu</code>.</li>
					</ul>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#query">Next: 2. Read query and search →</a></p>
			</div>

			<div id="query" role="tabpanel" aria-label="2. Read query and search" hidden>
				<section id="read">
	<h2>Read query</h2>
					<p>Refine the read query that was generated from the chosen table, on the menu settings screen.</p>
	<p class="hint">Read-only info cards on menu settings such as <b>About menu settings</b>, <b>Table info</b> and <b>JSON calls</b> have a gray background, a left line and a book icon to set them apart from settings cards. They start folded, and this browser remembers when you unfold one.</p>
	<ul>
		<li><b>Read (READ)</b>: the SELECT for the list, one per menu. Paging, sorting and search conditions are added without editing the query.</li>
		<li><b>Test query</b>: the DB checks the query without running it, and the parameter and result column tables are rebuilt. Saving runs the same check and refuses a broken query.</li>
		<li><b>Regenerate default query</b> (query editor): after table columns change, replaces the query with a draft for the current table.</li>
		<li><b>Read list columns</b> (menu settings): choose which result columns the list shows. Hidden columns leave the list and row details but stay in update forms. Dragging ⠿ changes the SELECT order of the read query. To take a column out of the list, hide it here rather than deleting it from the read query - updates and deletes may need it (row keys and so on).</li>
						<li>For a different column title in one menu, use an alias in the read query (see the label in <a class="link link-hover" href="#fields">4. Table fields</a>).</li>
	</ul>
				</section>
				<section id="search">
	<h2>Search settings</h2>
					<p>Adds search boxes above the list without editing the read query. <b>+ Add a search field</b> picks a result column; drag ⠿ to reorder.</p>
	<ul>
						<li><b>Search method</b>: contains, starts with, equals, range. A badge shows whether the chosen method can use an index (contains and starts with cannot). When a search box or keyword search cannot use an index, a warning shows under the menu settings title - the use screen read has a <a class="link link-hover" href="#use">10-second time limit</a>.</li>
						<li><b>Choice</b>: what fills the search box.
			<ul>
								<li><b>Type in</b>: a text box</li>
								<li><b>Value list</b>: a select from the table field value list (fields with one only)</li>
								<li><b>All DB values</b>: a select of the values in that column (up to 200, otherwise a text box)</li>
								<li><b>Search value list</b>: a <code>stored=shown</code> list used only for search (to offer some values)</li>
			</ul>
							A select searches with equals.
		</li>
		<li><b>Required</b>: the list shows only after searching with that box filled. When empty, nothing is read and a notice is shown (Excel and JSON too).</li>
						<li><b>Keyword search</b>: one keyword searches the chosen text columns together (case-insensitive).</li>
	</ul>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#edit">Next: 3. Insert, update, delete →</a></p>
			</div>

			<div id="edit" role="tabpanel" aria-label="3. Insert, update, delete" hidden>
				<section id="actions">
	<h2>Insert, update, delete</h2>
	<ul>
						<li>In the query settings of menu settings, <b>Add insert</b>, <b>Add update</b> and <b>Add delete</b> open a query draft for the table. The query name becomes the button name on the use screen.</li>
						<li>Values come in as <code>:name</code> parameters. Each parameter has a <b>role</b>:
			<ul>
								<li><b>Input</b>: a value entered in the insert or update form (required and default value are set here)</li>
								<li><b>Row key (from the selected row)</b>: a value of the row picked in the list (the update or delete target)</li>
								<li><b>Search</b>: a search box of the read query (top of the use screen)</li>
			</ul>
		</li>
						<li>An UPDATE or DELETE without a parameter in WHERE (changing every row) is not saved.</li>
						<li>An insert query without a row key also gets a <b>(query name) from Excel</b> button on the use screen (<a class="link link-hover" href="#use-excel">Excel</a>).</li>
	</ul>
				</section>
				<section id="query-run">
	<h2>Run query</h2>
					<p><b>Run query</b> on the query settings card of menu settings opens a dialog that runs a query on this menu's connection without saving it as an action. It needs menu settings access.</p>
	<ul>
						<li><b>Run read</b>: only SELECT and WITH (find for Mongo). Rows are not counted; the first 100 rows and the elapsed time are shown. The box starts with the menu's read query.</li>
						<li><code>:name</code> parameters get input boxes. Empty boxes are bound as NULL, so fill them and run again.</li>
						<li><b>Check changes</b>: runs several INSERT, UPDATE and DELETE statements joined with <code>;</code> (such as inserting many rows), then <b>rolls them back</b> and shows the table and row count of each statement. Nothing is applied yet.
			<ul>
								<li>UPDATE and DELETE need WHERE. Read statements and others such as DROP, TRUNCATE and ALTER are refused.</li>
								<li>SQL connections only (Mongo is not supported).</li>
			</ul>
		</li>
						<li><b>Apply</b>: appears after a passing check. The confirmation shows the current network (e.g. [RC]). All statements apply together, or all are cancelled if one fails. Editing the query after the check blocks applying, so check again.</li>
						<li>Applied queries (statements and row counts) are kept in <a class="link link-hover" href="#history">change history</a> as <b>Run query (changes)</b>. There is no revert, so prepare a query to undo it yourself.</li>
						<li>The check really runs and then rolls back, so auto-increment numbers may skip, and effects outside the DB (linked server calls and so on) are not rolled back.</li>
	</ul>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#fields">Next: 4. Table fields →</a></p>
			</div>

			<div id="fields" role="tabpanel" aria-label="4. Table fields" hidden>
				<section>
	<h2>Table fields</h2>
					<p>Open it with the <b>Table fields</b> button on menu settings. These are <b>per table</b>, not per menu, so menus on the same table change together (the menus sharing it are listed at the top). Set them per column:</p>
	<ul>
						<li><b>Label</b>: the column title and input label. Empty means the DB comment, then the column name. For a different title per menu, use an alias in the read query - single-quoted aliases (<code>game AS 'game'</code>, <code>name AS 'Promotion'</code>) and aliases with spaces or non-ASCII letters win over the label.</li>
						<li><b>Input type</b>: text, multi-line, number, date, date-time, boolean. Sets the input box, search methods and list look (numbers and booleans are right-aligned).</li>
						<li><b>Max length</b>: how many characters the insert and update forms accept.</li>
						<li><b>Value list</b>: one <code>stored=shown</code> per line (e.g. <code>1=Active</code>). The list shows the shown text (hover for the stored value) and the input becomes a select. Text values work as well as numbers.</li>
						<li><b>Date format</b>: how date and date-time fields look in the list (e.g. <code>yyyy.MM.dd</code>, <code>yyyy-MM-dd HH:mm</code>).</li>
						<li><b>Placeholder</b>: faint example text in empty insert, update and search boxes (e.g. <code>2026-12-01</code>). It is never saved as a value.</li>
						<li><b>Help</b>: text shown when hovering the ⓘ next to a label in insert and update forms.</li>
						<li><b>Sortable</b>: lets the list sort by clicking the column title. At first only first index columns are on, and index use is shown.</li>
						<li><b>Update</b>: whether update actions can change the value. PK, unique and auto-increment columns start off.</li>
						<li><b>Net copy row keys</b> (per table): columns that tell whether the receiving network already has the row when copying data (<a class="link link-hover" href="#netcopy">Net copy</a>). Used only when the table has neither a non-auto-increment PK nor a unique key.</li>
	</ul>
					<p class="hint">The columns are split into <b>Basic, List display and Input help</b> tabs. Changed boxes get a colored border (a hidden tab with changes shows a dot), and <b>Save</b> under the table saves every changed field at once (leaving without saving asks first).</p>
	<p class="hint">Value lists and date formats change only how values look; Excel, JSON and change history keep stored values. When table columns change, press <b>Reread columns</b> (your own Sortable and Update choices are kept).</p>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#manage">Next: History, net copy, JSON →</a></p>
			</div>

			<div id="manage" role="tabpanel" aria-label="History, net copy, JSON" hidden>
				<section id="history">
	<h2>Change history</h2>
	<p>There are three places: <b>All setting history</b> on the right of the project admin title (every project), <b>Settings history</b> on the right of a project name row (that project), and <b>History</b> on the right of the menu settings title (that menu, with <b>Menu setting changes</b> and <b>data changes</b> tabs).</p>
	<ul>
		<li><b>Menu setting changes</b>: menu, query, search and field settings changed on the admin screens (who, when, before → after).</li>
		<li><b>Data changes</b>: inserts, updates and deletes on the use screen, filtered by action, user and period.</li>
		<li><b>Pick several</b>: users, targets (setting changes) and actions (data changes) are picked several at a time as you type. Leave empty for all.</li>
						<li><b>Net copy</b>: the sending network logs "Net copy sent" (target and menus); the receiving network logs the changed settings and data under <code>user (net copy from &lt;network&gt;)</code>.</li>
	</ul>
				</section>
				<section id="netcopy">
					<h2>Net copy</h2>
					<p>Moves menu settings or data from one network to another dynamiccrud2. Only the target and source networks in the settings (<code>bluesky.dynamiccrud2.netcopy-*</code>) are used; without them there is no export button. No files are exchanged: pick on screen, the receiving network checks first and shows the result, and confirming saves it.</p>
	<ul>
						<li><b>Settings copy</b>: <b>Export to …</b> on the right of the project name row in admin → pick menus → <b>Check</b> → <b>Copy</b>. Projects, main menus, menus (queries, search, shown list columns, authority, hidden state) and the base table's field settings are matched by address name. Insert, update and delete queries that only the receiving network has are deleted.</li>
						<li><b>Data copy</b>: tick rows in a use screen list → <b>Export to …</b> → <b>Check</b> → <b>Copy</b>. The picked rows are read again from the base table and all table columns are sent (no join or computed columns). The receiving network needs the menu at the same address (copy settings first).</li>
						<li><b>Check result</b>: each item is new, changed (with the changed columns), same, or blocked (with the reason). Blocked items are listed first and left out when copying. Settings save all or nothing; data saves row by row, so only failed rows are left.</li>
		<li><b>Copy mode</b> (data):
			<ul>
								<li><b>Update the same row, insert otherwise</b> (default): the receiving network looks for the same row by a non-auto-increment PK → unique key → the table's <b>net copy row keys</b>. Auto-increment columns and Mongo ObjectId <code>_id</code> differ per network and are not used.</li>
								<li><b>Always insert</b>: every row is inserted as new without matching (auto-increment columns are numbered by the receiving network). Use it for log-like tables or tables without matching columns. Sending a row twice inserts it twice.</li>
			</ul>
		</li>
						<li><b>Permissions</b>: only <code>ROLE_ADMIN</code> or higher on the sending network sees the buttons and can send. You do not need to sign in to the receiving network - it only checks that the request was signed by the sending network.</li>
					</ul>
					<p class="hint">Most failures come from differences in the receiving DB or data (missing tables, columns or collections, connection failures, SQL dialect differences and so on). Fix the query or the DB for the receiving network and send again.</p>
				</section>
				<section id="json">
	<h2>JSON calls</h2>
					<p>Read and run in JSON instead of the screen. Call with the logged-in session (cookie); the same access and checks as the screen apply.</p>
	<ul>
						<li>Read: <code>GET /project/main-menu/menu/api</code> (same search parameters as the screen). The time and crowding limits are the same as the use screen (an earlier call is not stopped).</li>
		<li>Action: <code>POST …/api/action/{query id}</code>, body <code>{"inputs": {...}, "rows": [...]}</code></li>
						<li>Each menu's address, parameters and examples are on the <b>JSON calls</b> card in menu settings.</li>
						<li>Admin (projects, main menus, menus, queries, search settings, fields, change history, revert) is also available under <code>/admin/api/…</code> (settings access).</li>
	</ul>
					<p>Every JSON call's address, body and response can be read and tried in the <a class="link link-hover" href="/swagger-ui.html">API docs (Swagger UI)</a> (pick the use screen or admin group at the top).</p>
				</section>
			</div>
		</div>
	</div>
	@endif

	<div id="use-screen" role="tabpanel" aria-label="Use screen" hidden="${setup}">
		<p class="mb-4">The screen for viewing and changing data, opened by picking a menu from <b>All menus</b> (the logo at the top left, or <b>All menus</b> at the bottom of the project list at the top). Its address is <code>/project/main-menu/menu</code>.</p>
		<div data-guide-tabs>
			<div class="tabs tabs-box w-fit guide-subtabs" role="tablist" aria-label="Use screen features">
				<button type="button" class="tab" role="tab" aria-selected="true" aria-controls="use-nav">Menus</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use">Search and list</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use-edit">Insert, update, delete</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use-excel">Excel</button>
			</div>

			<div id="use-nav" role="tabpanel" aria-label="Menus">
				<section>
					<h2>Menus</h2>
					<ul>
						<li>The left side lists the project's menus. Click the project name at the top to switch to another project you can see; <b>All menus</b> at the bottom of that list (or the logo at the top left) shows every project and menu on one screen.</li>
						<li><b>All menus screen</b>: project cards sit in 1 to 3 columns to fit the width. Click a card's title row (chevron before it) to fold or unfold it (remembered in this browser); other cards stay in their own column and only the cards below move. <b>Collapse all / Expand all</b> at the top right changes every card and places them again in their original order. Typing a project, main menu or menu name in the find box keeps only matching menus and unfolds matching projects; clearing it (Esc) brings back the remembered folds. The number next to a name is the project's menu count.</li>
						<li><b>Admin</b> (with admin access) and <b>Guide</b> at the top right light up only on their own screens. On the use screen none is lit; the project name at the top left shows where you are.</li>
						<li><b>Collapse main menus</b>: click a main menu name (chevron before it), or the button next to <b>&lt;</b> at the top to collapse or expand all. This browser remembers it, and the main menu holding the current menu always stays open.</li>
						<li><b>Collapse the left menu</b>: the <b>&lt;</b> button at the top folds the whole left menu. The buttons show when the pointer is over the left menu.</li>
						<li><b>Left menu width</b>: starts at the longest menu name (very long names wrap). Drag the right edge to resize; this browser remembers it. Double-click the edge to fit names again (arrow keys ← → on the edge).</li>
						<li><b>Favorites</b>: hover a menu, or a project in the project list at the top, and click its star. It then also shows in the <b>Favorites</b> group at the top of that list (its own place and order stay). Menus in the group show their main menu name in small text below. Click the star again to remove it. Only this browser remembers it.</li>
						<li>Moving to another menu in the same main menu keeps the current search conditions.</li>
						<li><b>Menu settings</b> (button above the list): shown with admin access to the project (<code>ROLE_ADMIN</code> or higher); it opens this menu's settings screen.</li>
					</ul>
				</section>
			</div>

			<div id="use" role="tabpanel" aria-label="Search and list" hidden>
				<section>
					<h2>Search and list</h2>
					<ul>
						<li>Search with the search boxes and keyword search; click a sortable column title to sort. The page size is set in the basic info of menu settings.</li>
						<li>The detail icon at the end of a row shows all of its columns (except columns hidden from the list) vertically, with update and delete right there.</li>
						<li>Menus with a required search box show the list only after it is filled.</li>
					</ul>
				</section>
				<section id="use-limit">
					<h2>Search time limit</h2>
					<p>A list read (count + one page) must finish in <b>10 seconds</b>. Otherwise it is stopped and a notice is shown; narrow the search with boxes that use an index and search again. When a search box or keyword search cannot use an index, a hint under the search row says so in advance.</p>
					<ul>
						<li>Reading the same screen again (searching again or reloading) stops the read still running before it, so slow reads cannot pile up and keep the screen from opening.</li>
						<li>When reads crowd one connection (5 at once), a notice asks you to search again shortly.</li>
						<li>@if(setup)<a class="link link-hover" href="#json">JSON calls</a>@else JSON calls@endif have the same time and crowding limits (an earlier call is not stopped). Excel downloads allow 30 seconds.</li>
					</ul>
				</section>
			</div>

			<div id="use-edit" role="tabpanel" aria-label="Insert, update, delete" hidden>
				<section>
					<h2>Insert, update, delete</h2>
					<ul>
						<li>The <b>insert</b> button, a row's <b>update</b> button and the <b>delete</b> button for ticked rows (named after the queries) open in a dialog. On failure the reason shows in the dialog.</li>
						<li>Empty boxes show faint example text (placeholder), and hovering the ⓘ next to a label shows help.</li>
						<li>Update and delete are refused when someone changed the row after the list was opened. Reopen the list and try again.</li>
						@if(setup)
						<li>Inserts, updates and deletes are kept in <a class="link link-hover" href="#history">change history</a> (data changes) of menu settings, where updates and deletes can be reverted.</li>
						@endif
						@if(setup)
						<li>For <b>Export to …</b>, which sends ticked rows to another network, see <a class="link link-hover" href="#netcopy">Net copy</a>.</li>
						@endif
					</ul>
				</section>
			</div>

			<div id="use-excel" role="tabpanel" aria-label="Excel" hidden>
				<section>
					<h2>Excel download</h2>
					<p>Downloads with the current search conditions and sorting (menus that turned it on). The first row holds the list column titles.</p>
				</section>
				<section>
					<h2>Insert from Excel</h2>
					<p>The <b>(insert query name) from Excel</b> button inserts many rows at once: download the template, fill it from the second row and upload it. If any row is wrong, nothing is inserted and the row numbers and reasons are shown.</p>
					<ul>
						<li>Column names (first row) can be the template titles, the list titles (read query aliases) or the parameter names, so a downloaded list can be edited and uploaded as is (list-only columns such as numbers or dates are ignored).</li>
						<li>If a column name is in neither the template nor the list (a typo or a renamed title), nothing is inserted and that name is shown.</li>
						<li>Columns hidden from the list are still in the template and accepted when the insert query uses them.</li>
						<li>Empty cells take the insert query's default value; a required one without a default blocks that row. Up to 1,000 rows at a time.</li>
						@if(setup)
						<li>For more than 1,000 rows, use <a class="link" href="#query-run">Run query</a> in admin: several INSERT statements, <b>Check changes</b> → <b>Apply</b>.</li>
						@endif
					</ul>
				</section>
			</div>
		</div>
	</div>
</div>
