#!/usr/bin/env node
// verify-gate driver: open a gate screen in a logged-in Playwright profile and save evidence.
//
//   node drive.cjs login [--port 40199]
//       headed Chrome window; the user signs in once (GitHub). Closes itself when /stock no longer redirects to login.
//   node drive.cjs open --port 40199 --path /stock/asset-growth --out <dir> --name <step>
//       [--theme light|dark] [--width 1440] [--height 900] [--wait 6000] [--full]
//       [--scroll <css selector>] [--hover <css selector>] [--eval "<js expression>"] [--settle 800] [--locale ko|en]
//       writes <step>.png, <step>.txt (visible text of <main>), <step>.json (url, title, status, console errors, eval).
//
// Exit codes: 0 ok · 2 bad args/setup · 3 login expired (run `login`) · 4 error page (HTTP >= 400 or Whitelabel).
// Profile: ~/.verify-gate/profile (VERIFY_GATE_PROFILE). It is separate from the user's Chrome, so screen settings saved in
// localStorage (period, theme, chart scale) never leak into the user's browser.
const path = require("path");
const fs = require("fs");
const os = require("os");

const HOME = process.env.VERIFY_GATE_HOME || path.join(os.homedir(), ".verify-gate");
const PROFILE = process.env.VERIFY_GATE_PROFILE || path.join(HOME, "profile");

function loadPlaywright() {
	const tries = [
		process.env.VERIFY_GATE_NODE_MODULES,
		path.join(HOME, "node_modules"),
		path.join(os.homedir(), ".bluesky-qa", "node_modules"),
	].filter(Boolean);
	for (const dir of tries) {
		try {
			return require(path.join(dir, "playwright"));
		} catch (e) {}
	}
	console.error("playwright not found. Install once:  cd ~/.verify-gate && npm i playwright  (uses installed Chrome via channel 'chrome')");
	process.exit(2);
}

function args(argv) {
	const out = { _: [] };
	for (let i = 0; i < argv.length; i++) {
		const a = argv[i];
		if (a.startsWith("--")) {
			const k = a.slice(2);
			const v = argv[i + 1] && !argv[i + 1].startsWith("--") ? argv[++i] : true;
			out[k] = v;
		} else out._.push(a);
	}
	return out;
}

const a = args(process.argv.slice(2));
const cmd = a._[0];
const port = Number(a.port || 40199);
if (port === 40122 && !a["allow-shared"]) {
	console.error("refuse: 40122 is the shared gate. Launch your own (control.py launch) and pass its --port.");
	process.exit(2);
}
const base = `https://dev.bluesky.local:${port}`;
const isLogin = (url) => /\/login(\b|\/|\?|$)/.test(new URL(url).pathname) || url.includes("github.com/login");

(async () => {
	const { chromium } = loadPlaywright();
	if (cmd === "login") {
		const ctx = await chromium.launchPersistentContext(PROFILE, { channel: "chrome", headless: false, ignoreHTTPSErrors: true, viewport: { width: 1280, height: 900 } });
		const page = ctx.pages()[0] || (await ctx.newPage());
		await page.goto(base + "/stock/dashboard").catch(() => {});
		console.log("sign in in the opened window (GitHub). Waiting up to 10 minutes ...");
		const end = Date.now() + 10 * 60 * 1000;
		while (Date.now() < end) {
			await page.waitForTimeout(3000);
			try {
				if (new URL(page.url()).host.startsWith("dev.bluesky.local") && !isLogin(page.url())) {
					console.log("logged in:", new URL(page.url()).pathname);
					await ctx.close();
					return;
				}
			} catch (e) {}
		}
		console.error("login not completed");
		await ctx.close();
		process.exit(3);
	}
	if (cmd !== "open" || !a.path || !a.out || !a.name) {
		console.error("usage: node drive.cjs open --port P --path /stock/... --out DIR --name STEP [options]  |  node drive.cjs login");
		process.exit(2);
	}
	// Git Bash rewrites "/stock/x" into "C:/Program Files/Git/stock/x" - refuse that, and accept "stock/x" without the slash.
	if (/^[A-Za-z]:[\/]/.test(String(a.path))) {
		console.error("path was rewritten by Git Bash (" + a.path + "). Use `export MSYS_NO_PATHCONV=1` or pass the path without the leading slash: --path stock/dashboard");
		process.exit(2);
	}
	if (!String(a.path).startsWith("/")) a.path = "/" + a.path;
	fs.mkdirSync(a.out, { recursive: true });
	const ctx = await chromium.launchPersistentContext(PROFILE, {
		channel: "chrome", headless: true, ignoreHTTPSErrors: true,
		viewport: { width: Number(a.width || 1440), height: Number(a.height || 900) },
	});
	// theme is kept in localStorage by the layout - set it every run so a previous run's choice does not linger
	const theme = a.theme || "light";
	await ctx.addInitScript((t) => { try { localStorage.setItem("theme", t); } catch (e) {} }, theme);
	const page = ctx.pages()[0] || (await ctx.newPage());
	const consoleErrors = [];
	page.on("console", (m) => { if (m.type() === "error") consoleErrors.push(m.text()); });
	page.on("pageerror", (e) => consoleErrors.push("pageerror: " + e.message));
	let url = base + a.path;
	if (a.locale) url += (url.includes("?") ? "&" : "?") + "locale=" + a.locale;
	const resp = await page.goto(url, { waitUntil: "networkidle" }).catch((e) => { consoleErrors.push("goto: " + e.message); return null; });
	const status = resp ? resp.status() : null;
	if (!resp) {
		console.error("navigation failed: " + consoleErrors[consoleErrors.length - 1]);
		await ctx.close();
		process.exit(4);
	}
	if (isLogin(page.url())) {
		console.error("login expired: landed on " + page.url().split("?")[0] + " - run `node drive.cjs login`");
		await ctx.close();
		process.exit(3);
	}
	// htmx fragments and Chart.js are lazy - give them time after networkidle
	await page.waitForTimeout(Number(a.wait || 6000));
	if (a.scroll) await page.locator(a.scroll).first().scrollIntoViewIfNeeded().catch((e) => consoleErrors.push("scroll: " + e.message));
	if (a.hover) {
		await page.locator(a.hover).first().hover().catch((e) => consoleErrors.push("hover: " + e.message));
		await page.waitForTimeout(800);
	}
	let evalResult = null;
	if (a.eval) {
		try { evalResult = await page.evaluate((src) => (0, eval)(src), String(a.eval)); } catch (e) { evalResult = "eval error: " + e.message; }
		// a click done inside --eval starts a chart redraw (600ms) or an htmx swap - let it settle before the screenshot
		await page.waitForTimeout(Number(a.settle || 800));
	}
	const text = await page.evaluate(() => (document.querySelector("main") || document.body).innerText).catch(() => "");
	await page.screenshot({ path: path.join(a.out, a.name + ".png"), fullPage: !!a.full });
	fs.writeFileSync(path.join(a.out, a.name + ".txt"), text.slice(0, 20000), "utf8");
	const record = { step: a.name, url: page.url(), title: await page.title(), status, theme, consoleErrors, eval: evalResult, at: new Date().toISOString() };
	fs.writeFileSync(path.join(a.out, a.name + ".json"), JSON.stringify(record, null, 2), "utf8");
	// ?locale= is stored in the session cookie - put it back to ko so the next run does not open in English
	if (a.locale && a.locale !== "ko") await page.goto(base + "/stock/dashboard?locale=ko").catch(() => {});
	await ctx.close();
	const errorPage = (status && status >= 400) || text.includes("Whitelabel Error Page");
	console.log(JSON.stringify({ step: a.name, status, url: record.url.split("?")[0], consoleErrors: consoleErrors.length, eval: evalResult, png: path.join(a.out, a.name + ".png") }));
	process.exit(errorPage ? 4 : 0);
})().catch((e) => { console.error("FAIL:", e.message); process.exit(2); });
