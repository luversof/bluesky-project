#!/usr/bin/env node
// verify-dynamiccrud2 driver: act on the isolated instance like a user and save evidence.
//
//   node drive.cjs login [--port 40198]     headed Chrome; the user signs in once (GitHub), then it closes itself
//   node drive.cjs seed  [--port 40198]     baseline menu /verify/sample/product through the admin JSON API (setup, not proof)
//   node drive.cjs run   [--port 40198] --name STEP --path verify/sample/product [--width 1440] [--height 900]
//                        [--theme light|dark] [--locale ko|en] [--dismiss] --do "<action>" [--do "<action>" ...]
//
// Actions, in order, in one browser page. TARGET = button:NAME | link:NAME | checkbox:NAME | ... (any ARIA role) |
// label:TEXT | text:TEXT | css:SELECTOR. Append " #2" for the 2nd match. NAME/TEXT match exactly.
//   goto PATH · click TARGET · check TARGET · fill TARGET = VALUE · select TARGET = OPTION · pick LABEL = OPTION (combobox)
//   press KEY · expect TARGET · absent TARGET · value TARGET = VALUE · count TARGET = N · upload TARGET = FILE (in the evidence folder)
//   download TARGET (saved as evidence) · eval JS (result saved) · shot NAME
//
// Writes STEP.png (final screen), STEP.aria.txt, STEP.json (url, steps, dialogs, console errors, eval, downloads).
// Exit codes: 0 ok · 1 an action or expectation failed · 2 bad args/setup · 3 login expired · 4 error page.
const path = require("path");
const fs = require("fs");
const os = require("os");

const HOME = process.env.VERIFY_DC2_HOME || path.join(os.homedir(), ".verify-dynamiccrud2");
// login is shared with verify-gate: the session cookie covers every *.bluesky.local app on any port
const PROFILE = process.env.VERIFY_DC2_PROFILE || path.join(os.homedir(), ".verify-gate", "profile");
const TIMEOUT = 8000;

function fail(code, message) {
	console.error(message);
	process.exit(code);
}

function loadPlaywright() {
	for (const dir of [HOME, path.join(os.homedir(), ".verify-gate"), path.join(os.homedir(), ".bluesky-qa")]) {
		try {
			const root = path.join(dir, "node_modules", "playwright");
			return { chromium: require(root).chromium, expect: require(path.join(root, "test")).expect };
		} catch (e) {}
	}
	fail(2, "playwright not found. Install once: cd ~/.verify-dynamiccrud2 && npm i playwright  (uses the installed Chrome)");
}

function parseArgs(argv) {
	const out = { do: [], port: "40198", _: [] };
	for (let i = 0; i < argv.length; i++) {
		if (!argv[i].startsWith("--")) out._.push(argv[i]);
		else if (argv[i] === "--dismiss") out.dismiss = true;
		else if (argv[i] === "--do") out.do.push(argv[++i]);
		else out[argv[i].slice(2)] = argv[++i];
	}
	return out;
}

const args = parseArgs(process.argv.slice(2));
const command = args._[0];
const base = `https://dev.bluesky.local:${args.port}`;
const isLogin = (url) => new URL(url).port !== String(args.port);

function loadState() {
	const file = path.join(HOME, "runs", `${args.port}.json`);
	if (!fs.existsSync(file)) fail(2, `no run on ${args.port}: control.py launch first (this driver never opens other instances)`);
	return JSON.parse(fs.readFileSync(file, "utf8"));
}

async function openProfile(chromium, options) {
	// another verify-gate drive may hold the profile for a few seconds
	for (let left = 15; ; left--) {
		try {
			return await chromium.launchPersistentContext(PROFILE, { channel: "chrome", ignoreHTTPSErrors: true, ...options });
		} catch (e) {
			if (!left) throw new Error("login profile is busy or broken: " + e.message.split("\n")[0]);
			await new Promise((r) => setTimeout(r, 2000));
		}
	}
}

/** Fresh browser with only the login cookies: screen settings of earlier runs (localStorage) never leak in. */
async function openLoggedIn(chromium, options) {
	const profile = await openProfile(chromium, { headless: true });
	const cookies = (await profile.cookies()).filter((c) => c.domain.endsWith("bluesky.local") && c.name === "BLUESKY_SESSION");
	await profile.close();
	const browser = await chromium.launch({ channel: "chrome", headless: true });
	const context = await browser.newContext({ ignoreHTTPSErrors: true, acceptDownloads: true, ...options });
	await context.addCookies(cookies);
	return { browser, context };
}

async function login(chromium) {
	const context = await openProfile(chromium, { headless: false, viewport: { width: 1280, height: 900 } });
	const page = context.pages()[0] || (await context.newPage());
	await page.goto(base + "/admin").catch(() => {});
	console.log("sign in in the opened window (GitHub). Waiting up to 10 minutes ...");
	for (const end = Date.now() + 600000; Date.now() < end; await page.waitForTimeout(2000)) {
		if (page.url().startsWith(base)) {
			console.log("logged in");
			return context.close();
		}
	}
	await context.close();
	fail(3, "login not completed");
}

async function seed(chromium) {
	const { browser, context } = await openLoggedIn(chromium);
	const call = async (method, url, data) => {
		const r = await context.request.fetch(base + "/admin/api" + url, { method, data, maxRedirects: 0 });
		if (r.status() === 401 || r.status() === 302) fail(3, "login expired - run `node drive.cjs login`");
		if (r.status() === 403) fail(2, "logged in, but the account has no ROLE_ADMIN");
		if (!r.ok()) fail(1, `${method} ${url} -> ${r.status()} ${(await r.text()).slice(0, 400)}`);
		return r.status() === 204 ? null : r.json();
	};
	if ((await call("GET", "/projects")).some((p) => p.project.code === "verify")) {
		console.log("already seeded: /verify/sample/product");
		return browser.close();
	}
	const project = await call("POST", "/projects", { code: "verify", name: "검증" });
	const mainMenu = await call("POST", `/projects/${project.id}/main-menus`, { code: "sample", name: "표본" });
	const menu = await call("POST", `/main-menus/${mainMenu.id}/menus`, {
		code: "product", name: "상품", connectionName: "verify_sample", schema: "public", table: "product" });
	for (const [kind, name] of [["INSERT", "상품 입력"], ["UPDATE", "상품 수정"], ["DELETE", "상품 삭제"]]) {
		const draft = await call("GET", `/menus/${menu.id}/queries/draft?kind=${kind}`);
		await call("POST", `/menus/${menu.id}/queries`, { kind, name, queryText: draft.queryText });
	}
	await call("PUT", `/menus/${menu.id}/search`, { fields: { name: { operator: "CONTAINS" }, category: { operator: "EQUALS" } }, keyword: [] });
	console.log(`seeded ${base}/verify/sample/product · manage ${base}/admin/menu/${menu.id}`);
	await browser.close();
}

function target(page, spec) {
	const nth = spec.match(/ #(\d+)$/);
	const [, kind, name] = spec.replace(/ #\d+$/, "").match(/^(\w+):([\s\S]+)$/) || fail(2, `bad target "${spec}" (use role:NAME, label:, text: or css:)`);
	const found = kind === "css" ? page.locator(name)
		: kind === "label" ? page.getByLabel(name, { exact: true })
		: kind === "text" ? page.getByText(name, { exact: true })
		: page.getByRole(kind, { name, exact: true });
	return nth ? found.nth(Number(nth[1]) - 1) : found;
}

async function act(page, expect, action, record, out) {
	const [, verb, rest = ""] = action.match(/^(\w+)\s*([\s\S]*)$/) || [];
	const eq = rest.indexOf(" = ");
	const on = eq < 0 ? rest : rest.slice(0, eq);
	const value = eq < 0 ? "" : rest.slice(eq + 3);
	switch (verb) {
		case "goto": await page.goto(base + "/" + rest.replace(/^\//, ""), { waitUntil: "load" }); break;
		case "click": await target(page, on).click(); break;
		case "check": await target(page, on).check(); break;
		case "fill": await target(page, on).fill(value); break;
		case "select": await target(page, on).selectOption({ label: value }); break;
		case "pick":
			await page.getByRole("combobox", { name: on, exact: true }).fill(value);
			await page.locator(`[role=option][data-label=${JSON.stringify(value)}]:visible`).first().click();
			break;
		case "press": await page.keyboard.press(rest); break;
		case "upload": await target(page, on).setInputFiles(path.resolve(out, value)); break;
		case "expect": await expect(target(page, rest).first()).toBeVisible(); break;
		case "absent": await expect(target(page, rest)).toHaveCount(0); break;
		case "value": await expect(target(page, on)).toHaveValue(value); break;
		case "count": await expect(target(page, on)).toHaveCount(Number(value)); break;
		case "download": {
			const [download] = await Promise.all([page.waitForEvent("download"), target(page, rest).click()]);
			const file = path.join(out, `${args.name}-${download.suggestedFilename()}`);
			await download.saveAs(file);
			record.downloads.push(file);
			break;
		}
		case "eval": record.eval.push(await page.evaluate((src) => (0, eval)(src), rest)); break;
		case "shot": await page.screenshot({ path: path.join(out, `${args.name}-${rest}.png`) }); break;
		default: fail(2, `unknown action "${action}"`);
	}
}

async function run(chromium, expect) {
	if (!args.name || args.path === undefined || !args.do.length) fail(2, "usage: node drive.cjs run --name STEP --path verify/sample/product --do \"...\" (see the file header)");
	if (/^[A-Za-z]:[\\/]/.test(args.path)) fail(2, "path was rewritten by Git Bash - pass it without the leading slash: --path admin");
	const out = loadState().evidence;
	const { browser, context } = await openLoggedIn(chromium, { locale: args.locale === "en" ? "en-US" : "ko-KR", viewport: { width: Number(args.width || 1440), height: Number(args.height || 900) } });
	await context.addInitScript((t) => localStorage.setItem("dc2-theme", t), args.theme || "light");
	context.setDefaultTimeout(TIMEOUT);
	expect = expect.configure({ timeout: TIMEOUT });
	const page = await context.newPage();
	const record = { step: args.name, ok: false, start: args.path, steps: [], dialogs: [], consoleErrors: [], eval: [], downloads: [] };
	page.on("console", (m) => m.type() === "error" && record.consoleErrors.push(m.text()));
	page.on("pageerror", (e) => record.consoleErrors.push("pageerror: " + e.message));
	page.on("dialog", (d) => {
		record.dialogs.push(`${args.dismiss ? "dismissed" : "accepted"}: ${d.message()}`);
		return args.dismiss ? d.dismiss() : d.accept();
	});
	const response = await page.goto(base + "/" + args.path.replace(/^\//, ""), { waitUntil: "load" });
	let code = isLogin(page.url()) ? 3 : response.status() >= 400 ? 4 : 0;
	if (!code) {
		for (const action of args.do) {
			try {
				await act(page, expect, action, record, out);
				record.steps.push("ok   " + action);
			} catch (e) {
				record.steps.push("FAIL " + action + " :: " + e.message.replace(/\u001b\[[0-9;]*m/g, "").split("\n").slice(0, 6).join(" | "));
				code = 1;
				break;
			}
		}
	}
	await page.waitForLoadState("networkidle").catch(() => {});
	Object.assign(record, { ok: code === 0, url: page.url(), status: response.status(), title: await page.title(), at: new Date().toISOString() });
	await page.screenshot({ path: path.join(out, args.name + ".png") });
	fs.writeFileSync(path.join(out, args.name + ".aria.txt"), await page.locator("body").ariaSnapshot());
	fs.writeFileSync(path.join(out, args.name + ".json"), JSON.stringify(record, null, 2));
	await browser.close();
	console.log(record.steps.join("\n"));
	for (const key of ["dialogs", "consoleErrors", "eval", "downloads"]) if (record[key].length) console.log(`${key}: ${JSON.stringify(record[key])}`);
	console.log(`${["ok", "FAILED", "", "LOGIN EXPIRED - run `node drive.cjs login`", "ERROR PAGE"][code]} · ${record.url} · ${path.join(out, args.name)}.{png,aria.txt,json}`);
	process.exit(code);
}

(async () => {
	const commands = { login, seed, run };
	if (!commands[command]) fail(2, "usage: node drive.cjs login | seed | run (see the file header)");
	const { chromium, expect } = loadPlaywright();
	loadState();
	await commands[command](chromium, expect);
})().catch((e) => fail(2, "FAIL: " + e.message));
