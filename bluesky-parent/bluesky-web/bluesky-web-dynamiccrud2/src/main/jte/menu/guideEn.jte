<%-- Guide body (English). Uses the same names as the screen text (messages_en.properties) - keep them in step --%>
<nav class="guide-toc" aria-label="Contents">
	<a href="#structure">Structure</a>
	<a href="#start">Getting started</a>
	<a href="#read">Read query</a>
	<a href="#search">Search settings</a>
	<a href="#actions">Insert, update, delete</a>
	<a href="#query-run">Run query</a>
	<a href="#fields">Table fields</a>
	<a href="#access">Permissions and hiding</a>
	<a href="#use">Using a screen</a>
	<a href="#history">Change history</a>
	<a href="#netcopy">Network copy</a>
	<a href="#json">JSON calls</a>
</nav>

<section id="structure">
	<h2>Structure</h2>
	<p>Turns one DB table into a list, search, insert, update and delete screen. Screens are grouped in three levels.</p>
	<ul>
		<li><b>Project</b> › <b>Main menu</b> › <b>Menu</b>. The screen address is <code>/project/main-menu/menu</code> (each path name).</li>
		<li>A <b>menu</b> has one base table, one <b>read query</b> for the list, and as many <b>insert, update and delete queries</b> as needed.</li>
		<li>How columns look (label, input type, value list and so on) is set in <b>table fields</b> and shared by every menu on that table.</li>
	</ul>
</section>

<section id="start">
	<h2>Getting started</h2>
	<ol>
		<li>Top <b>Admin</b> → add a project (name, path name).</li>
		<li>Add a main menu under the project.</li>
		<li>Under the main menu, <b>Add menu</b>: pick a connection and a table, and the read query and fields are created.</li>
		<li>Click the menu name to refine queries and search settings. The address next to the title opens the screen.</li>
	</ol>
	<p class="hint">The <b>?</b> next to each add field explains what to enter. With many main menus, collapse one with the chevron next to its name, or all of them with the button next to the project name (remembered in this browser).</p>
	<p class="hint">Path names use lowercase letters, digits and -. Changing one stops the old address from opening.</p>
</section>

<section id="read">
	<h2>Read query</h2>
	<p>The read query created from the table you picked when adding the menu is refined on the menu settings screen.</p>
	<ul>
		<li><b>Read (READ)</b>: the SELECT that reads the list, one per menu. Paging, sorting and search conditions are added without editing it.</li>
		<li><b>Test query</b>: the DB checks it without running it and the parameter and result tables are rebuilt. Saving runs the same check and refuses a failing query.</li>
		<li><b>Regenerate default query</b> (query editor): replaces the query with a draft for the current table columns, for when the table changed.</li>
		<li><b>Show in list</b> (menu settings): choose which result columns show in the list. Hidden columns leave the list and row details; update forms still show them. Dragging ⠿ changes the SELECT order of the read query.</li>
	</ul>
</section>

<section id="search">
	<h2>Search settings</h2>
	<p>Adds search boxes above the list without editing the read query. Pick result columns with <b>+ Add a search field</b> and reorder with ⠿.</p>
	<ul>
		<li><b>Match</b>: partial match, prefix match, exact match, range. A badge shows whether it can use an index (partial and prefix matches cannot). When a search box or keyword search cannot use an index, a warning shows under the menu settings title - reading the list on the screen has a <a class="link" href="#use">10-second time limit</a>.</li>
		<li><b>Pick</b>: what fills the box.
			<ul>
				<li><b>Type</b>: a text input</li>
				<li><b>Value list</b>: a select of the field's value list (fields that have one)</li>
				<li><b>All DB values</b>: a select of the values actually in that column (up to 200; more falls back to a text input)</li>
				<li><b>Search-only list</b>: a <code>stored=shown</code> list used only for search (to offer some values only)</li>
			</ul>
			Picking from a select searches by exact match.
		</li>
		<li><b>Required</b>: the list shows only after searching with that box filled. When empty, nothing is read and a notice is shown (Excel and JSON too).</li>
		<li><b>Keyword search columns</b>: one keyword searches the chosen text columns together (case-insensitive).</li>
	</ul>
</section>

<section id="actions">
	<h2>Insert, update, delete</h2>
	<ul>
		<li><b>Insert, update, delete</b>: <b>Add insert</b>, <b>Add update</b> and <b>Add delete</b> open a draft query for the table in a layer.</li>
		<li>Values come in as <code>:name</code> parameters, each with a <b>role</b>:
			<ul>
				<li><b>Input</b>: a value from the insert or update form</li>
				<li><b>Row key (from the selected row)</b>: a value of the row picked in the list (the target of update or delete)</li>
				<li><b>Search</b>: a search box of the read query (top of the screen)</li>
			</ul>
		</li>
		<li>UPDATE or DELETE without a parameter in WHERE (changing every row) is not saved.</li>
	</ul>
</section>

<section id="query-run">
	<h2>Run query</h2>
	<p>Click <b>Run query</b> in the Queries card of menu settings to open a layer. It runs a query on this menu's connection without saving it as an action. It needs permission to manage the menu.</p>
	<ul>
		<li><b>Run read</b>: runs SELECT and WITH (find for Mongo) only. Shows up to the first 100 rows without counting, with the elapsed time. The box starts with the menu's read query.</li>
		<li><code>:name</code> parameters get input boxes. Blank values are sent as NULL, so fill them in and run again.</li>
		<li><b>Check changes</b>: runs several INSERT, UPDATE and DELETE statements separated by <code>;</code> (for example inserting many rows), then <b>rolls them back</b> and shows the table and rows for each statement. Nothing is applied yet.
			<ul>
				<li>UPDATE and DELETE need a WHERE clause. Reads and other statements such as DROP, TRUNCATE and ALTER are refused.</li>
				<li>SQL connections only (not Mongo).</li>
			</ul>
		</li>
		<li><b>Apply</b>: shown after a passing check. The confirmation names the current network (setting <code>net-name</code>, for example [RC]). All statements are committed together, or none if any fails. Editing the query after the check blocks applying, so check again.</li>
		<li>Applied queries (statements and rows) appear in the <a class="link" href="#history">change history</a> as <b>Run query (changes)</b>. There is no revert, so prepare your own undo query.</li>
		<li>A check really runs the statements before rolling back, so auto-increment numbers may be skipped and effects outside the database (linked server calls and the like) are not undone.</li>
	</ul>
</section>

<section id="fields">
	<h2>Table fields</h2>
	<p>Open them with the <b>table fields</b> button on the menu settings screen. Set them per column.</p>
	<ul>
		<li><b>Label</b>: column title and input name. Empty uses the DB comment, then the column name. Labels are shared by every menu on the table; when a menu needs its own title, set it with an alias in the read query - a single-quoted alias (<code>game AS 'game'</code>) or an alias with spaces or non-Latin letters wins over the label.</li>
		<li><b>Input type</b>: text, multi-line, number, date, date-time, boolean. Sets the input, how search works and how the list looks (numbers and booleans align right).</li>
		<li><b>Max length</b>: characters allowed on the insert and update forms.</li>
		<li><b>Value list</b>: one <code>stored=shown</code> per line (for example <code>1=Active</code>). The list shows the text (the stored value on hover) and inputs become a select. Works for text values too, not only numbers.</li>
		<li><b>Date format</b>: how date and date-time fields look in the list (for example <code>yyyy.MM.dd</code>, <code>yyyy-MM-dd HH:mm</code>).</li>
		<li><b>Placeholder</b>: example text shown faintly in an empty add, change or search box (for example <code>2026-12-01</code>). It is not saved as a value.</li>
		<li><b>Help</b>: text shown when hovering the ⓘ next to the label on the add and change forms.</li>
		<li><b>Sortable</b>: lets users sort by clicking the column title. At first only fields that lead an index are on; whether an index is used is shown.</li>
		<li><b>Update</b>: whether update actions can change the value. Primary key, unique and auto-increment columns start off.</li>
		<li><b>Network copy row key</b> (per table): columns that decide whether the same row already exists on the receiving network when copying data (<a class="link" href="#netcopy">Network copy</a>). Used only when there is no non auto-increment primary key or unique key.</li>
	</ul>
	<p class="hint">Changed boxes get a colored border, and <b>Save</b> under the table saves all changed fields at once (leaving the screen without saving asks first).</p>
	<p class="hint">Value lists and date formats change only how values look; Excel, JSON and change history keep stored values. When table columns change, press <b>Reread columns</b> (your own Sortable and Update choices are kept).</p>
</section>

<section id="access">
	<h2>Permissions and hiding</h2>
	<ul>
		<li><b>Permission</b> (menu): one role (for example <code>ROLE_ADMIN</code>). Empty means any signed-in user.</li>
		<li><b>Run permission</b> (per query): empty follows the menu permission.</li>
		<li>Roles: <code>ROLE_MASTER</code> &gt; <code>ROLE_ADMIN</code> &gt; <code>ROLE_USER</code>, a higher role includes the lower ones. Admin screens need <code>ROLE_ADMIN</code> or higher.</li>
		<li><b>Hiding</b> (eye icon):
			<ul>
				<li>Menu: leaves the menu list and no longer opens by address.</li>
				<li>Project, main menu: the menus under it leave the list and no longer open by address either.</li>
			</ul>
		</li>
		<li><b>Copy menu</b>: copies queries and search settings, hidden. Show it after editing.</li>
	</ul>
</section>

<section id="use">
	<h2>Using a screen</h2>
	<ul>
		<li>Search with the search boxes and keyword search; click a sortable column title to sort. Page size is set in the menu's basic settings.</li>
		<li><b>Search time limit</b>: reading the list (count + one page) must finish within <b>10 seconds</b>. Past that the read stops and a notice is shown; narrow the conditions with indexed search boxes and search again. Search boxes and keyword search that cannot use an index are announced under the search row in advance.
			<ul>
				<li>Reading the same screen again (search again, reload) stops the read still running before it, so slow reads do not pile up and block the screen.</li>
				<li>When too many reads run on one connection (5 at once), a notice asks you to search again in a moment.</li>
				<li><a class="link" href="#json">JSON calls</a> have the same time and crowding limits (an earlier call is not stopped). Excel downloads allow 30 seconds.</li>
			</ul>
		</li>
		<li>The insert button, a row's update button and the delete button for checked rows (named after their queries) open in a layer. Failures show the reason there.</li>
		<li>Update and delete are refused when someone changed the row after you opened the list. Reopen the list and try again.</li>
		<li><b>Excel</b>: downloads with the current search conditions (menus that turned it on).</li>
		<li><b>(insert query name) from Excel</b>: download the template, fill it in and upload it. If any row is wrong, nothing is inserted and the row numbers and reasons are shown.</li>
		<li>The left side lists the project's menus; click the project name at the top to switch to another project you can see. Collapse a main menu by its name, or all of them with the button at the top (remembered in this browser; the main menu of the current menu stays open).</li>
		<li><b>Left menu width</b>: starts fitted to the longest menu name (very long names wrap). Drag the right edge of the left menu to resize it; the width is remembered in this browser. Double-click the edge to fit the names again (← → on the edge with the keyboard). The <b>&lt;</b> button at the top collapses the menu.</li>
		<li>For <b>Export to …</b> on a list, which sends rows to another network, see <a class="link" href="#netcopy">Network copy</a>.</li>
	</ul>
</section>

<section id="history">
	<h2>Change history</h2>
	<ul>
		<li><b>Menu setting changes</b>: menu, query, search and field settings changed on admin screens (who, when, before → after).</li>
		<li><b>Data changes</b>: inserts, updates and deletes made on screens, filtered by action, user and dates.</li>
		<li><b>Network copy</b>: the sending network records "Sent by network copy" (target and menus); on the receiving network, the changed settings and data are recorded under <code>user (sb network copy)</code> (the sending network name).</li>
	</ul>
</section>

<section id="netcopy">
	<h2>Network copy</h2>
	<p>Moves menu settings or data from one network to another dynamiccrud2. Only the target and source networks in the settings (<code>bluesky.dynamiccrud2.netcopy-*</code>) are used; without them there is no export button. No files are exchanged: pick on screen, the receiving network checks first and shows the result, and confirming saves it.</p>
	<ul>
		<li><b>Copy settings</b>: on the admin screen, <b>Export to …</b> on the project name row → choose menus → <b>Check</b> → <b>Copy</b>. Projects, main menus and menus (queries, search, list columns, permissions, hidden state) and the field settings of the base tables are matched by path name. Insert, update and delete queries that exist only on the receiving side are removed.</li>
		<li><b>Copy data</b>: check rows in a list → <b>Export to …</b> → <b>Check</b> → <b>Copy</b>. The rows are read again from the base table and every table column is sent (join and computed columns are not). The receiving network needs a menu at the same address (copy the settings first).</li>
		<li><b>Check result</b>: each item is New, Changed (with the columns), Same or Cannot copy (with the reason). Failures are listed first and left out when copying. Settings are saved all or nothing; data is saved row by row and only the failed rows remain.</li>
		<li><b>Copy mode</b> (data):
			<ul>
				<li><b>Update the same row or insert</b> (default): finds the same row on the receiving network by a non auto-increment primary key, then a unique key, then the table's <b>network copy row key</b>. Auto-increment columns and Mongo ObjectId <code>_id</code> differ per network and are not used.</li>
				<li><b>Always insert</b>: inserts every row as a new row without matching (auto-increment columns are assigned by the receiving network). Use it for tables that only accumulate, like logs, or tables with no column to identify a row. Sending the same row twice inserts it twice.</li>
			</ul>
		</li>
		<li><b>Permissions</b>: only <code>ROLE_ADMIN</code> or higher on the sending network sees the buttons and can send. You do not need to sign in to the receiving network - it only checks that the request was signed by the sending network.</li>
	</ul>
	<p class="hint">Most failures come from differences in the receiving DB or data (missing tables, columns or collections, connection failures, SQL dialect differences and so on). Fix the query or the DB for the receiving network and send again.</p>
</section>

<section id="json">
	<h2>JSON calls</h2>
	<p>Read and run a menu as JSON instead of the screen. Call with the signed-in session (cookie); the same permissions and checks apply.</p>
	<ul>
		<li>Read: <code>GET /project/main-menu/menu/api</code> (search parameters as on the screen)</li>
		<li>Action: <code>POST …/api/action/{query id}</code>, body <code>{"inputs": {...}, "rows": [...]}</code></li>
		<li>Each menu's addresses, parameters and examples are in the <b>JSON calls</b> card on its settings screen.</li>
		<li>Administration (projects, main menus, menus, queries, search settings, fields, history and revert) is callable under <code>/admin/api/…</code> (setting-management permission).</li>
	</ul>
	<p>Addresses, bodies and responses of every JSON call are in the <a class="link" href="/swagger-ui.html">API docs (Swagger UI)</a>, where you can also try them (pick the use or admin group at the top).</p>
</section>
