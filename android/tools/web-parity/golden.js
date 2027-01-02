// Runs the rules inside ClockWall/clock-wall.html on the shared test cases and writes
// the results the Kotlin port must match, one file per time zone:
//   android/shared/src/commonTest/resources/parity/expected/<Zone_Name>.json
//
// The functions are copied out of the page's source by name and run as they are,
// so this checks the real web code, not a re-implementation of it.
//
// Run:   node golden.js           write the expected files
//        node golden.js --check   fail if they are out of date (for CI)
"use strict";
const fs = require("fs");
const path = require("path");
const vm = require("vm");
const { execFileSync } = require("child_process");

const ROOT = path.join(__dirname, "../..");
const PAGE = path.join(ROOT, "../ClockWall/clock-wall.html");
const DIR = path.join(ROOT, "shared/src/commonTest/resources/parity");
const cases = JSON.parse(fs.readFileSync(path.join(DIR, "cases.json"), "utf8"));
const zoneFile = (tz) => path.join(DIR, "expected", tz.replace(/\//g, "_") + ".json");

// ---------- Parent: run once per time zone in a child process ----------
if (!process.env.PARITY_CHILD) {
  const check = process.argv.includes("--check");
  let stale = 0;
  for (const tz of cases.timeZones) {
    const out = execFileSync(process.execPath, [__filename], {
      env: Object.assign({}, process.env, { TZ: tz, PARITY_CHILD: "1" }),
      maxBuffer: 64 * 1024 * 1024
    }).toString();
    const file = zoneFile(tz);
    if (check) {
      const old = fs.existsSync(file) ? fs.readFileSync(file, "utf8") : "";
      if (old !== out) { console.error("Out of date: " + path.relative(ROOT, file)); stale++; }
    } else {
      fs.writeFileSync(file, out);
      console.log("Wrote " + path.relative(ROOT, file));
    }
  }
  if (stale) { console.error("Run: node tools/web-parity/golden.js"); process.exit(1); }
  return;
}

// ---------- Child: pull the functions out of the page ----------
const html = fs.readFileSync(PAGE, "utf8");
const icalSrc = html.slice(html.indexOf("/*ICAL-START*/"), html.indexOf("/*ICAL-END*/"));
const main = html.slice(html.indexOf("(function () {\n  var DAYS"));

// Reads from `start` to the end of a balanced block or statement, skipping strings.
function scan(src, start, untilSemicolon) {
  let depth = 0, i = start, q = null, opened = false;
  for (; i < src.length; i++) {
    const c = src[i];
    if (q) { if (c === "\\") { i++; } else if (c === q) { q = null; } continue; }
    if (c === '"' || c === "'") { q = c; continue; }
    // Functions count braces only: a regex like /[.)]/ would throw off a bracket count.
    const opens = untilSemicolon ? "{[(" : "{", closes = untilSemicolon ? "}])" : "}";
    if (opens.indexOf(c) >= 0) { depth++; opened = true; }
    else if (closes.indexOf(c) >= 0) {
      depth--;
      if (!untilSemicolon && depth === 0 && c === "}" && opened) { return src.slice(start, i + 1); }
    } else if (untilSemicolon && depth === 0 && c === ";") { return src.slice(start, i + 1); }
  }
  throw new Error("Unbalanced source from " + start);
}
function fn(name) {
  const at = main.indexOf("  function " + name + "(");
  if (at < 0) throw new Error("function not found in clock-wall.html: " + name);
  // Braces inside the function's regexes are balanced, so a brace count is enough here.
  return scan(main, at, false);
}
function decl(name) {
  const at = main.indexOf("  var " + name + " =");
  if (at < 0) throw new Error("var not found in clock-wall.html: " + name);
  return scan(main, at, true);
}

const FUNCS = ["pad", "timeLabel", "rangeLabel", "midnight", "dayDiff", "dayLabel", "shortDay", "longDay",
  "whenLabel", "stamp", "wmo", "isTodoTitle", "todoItems", "todoState", "todoLabel", "buildWeek", "isoLocal",
  "hourText", "rainAlert", "subIndex", "airQuality", "renderCountdowns", "nextEvent", "nextKicker",
  "shortRain", "firstCountdown", "cdText", "cleanTitles", "nightNow", "sunTimes", "hexRgb", "mixRgb",
  "rgbHex", "clamp01", "lightState", "moonPhase", "battLeft",
  "peopleColors", "initialOf", "namePrefix", "mergePeople", "whoMark", "withWho",
  "expandRange", "monthGrid", "buildMonth", "monthView", "shortTime"];
const VARS = ["DAYS", "MONTHS", "WEEK", "TODO_KEEP", "CD_AHEAD", "PEOPLE_COLORS", "PEOPLE_MAX", "PM25", "AQ_CATS", "MARK", "SKY", "ARCS"];

const RealDate = Date;
let NOW = 0;
class FakeDate extends RealDate {
  constructor(...a) { if (a.length === 0) { super(NOW); } else { super(...a); } }
  static now() { return NOW; }
}

// A tiny stand-in for the DOM, enough for renderCountdowns
function node() { return { children: [], text: null, appendChild(c) { this.children.push(c); } }; }
const ctx = {
  Date: FakeDate, Math, JSON, String, Object, parseInt, isNaN,
  window: {}, saved: {},
  el(tag, cls, text) { const n = node(); if (text !== undefined && text !== null) n.text = String(text); return n; },
  clear(n) { n.children = []; return n; },
  $(id) { return node(); },
  save(k, v) { ctx.saved[k] = String(v); }
};
ctx.window = ctx;
vm.createContext(ctx);
vm.runInContext(
  icalSrc + "\n" +
  "var h24 = false, showWeather = true, showTodos = true, todoReady = true, cdMode = 'mark', layout = 'a';\n" +
  "var nightOn = true, nFrom = 22, nTo = 6, preview = false;\n" +
  "var events = [], todoEvents = [], cdEvents = [], ticks = {}, people = [], matchNames = true, calTexts = null, monthCache = {};\n" +
  "var WEATHER, WEATHER_UPDATED, WEATHER_PLACE, AIR, AIR_UPDATED;\n" +
  VARS.map(decl).join("\n") + "\n" + FUNCS.map(fn).join("\n"),
  ctx, { filename: "clock-wall.html (extracted)" });
const run = (code) => vm.runInContext(code, ctx);

// ---------- Helpers ----------
function localMs(s) {   // "2026-03-09T10:00" as this zone's local time
  const m = /^(\d+)-(\d+)-(\d+)T(\d+):(\d+)$/.exec(s);
  return new RealDate(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]).getTime();
}
const readText = (f) => fs.readFileSync(path.join(DIR, f), "utf8");
const readJson = (f) => JSON.parse(readText(f));
function setData(weatherFile, weatherUpdated, air) {
  ctx.WEATHER = weatherFile ? readJson(weatherFile) : undefined;
  ctx.WEATHER_UPDATED = weatherUpdated || undefined;
  ctx.AIR = air ? readJson("air.json") : undefined;
  ctx.AIR_UPDATED = undefined;
}
// Same steps as useCalendar() in the page
function loadCalendar(ics) {
  const now = new FakeDate();
  const from = new FakeDate(now.getFullYear(), now.getMonth(), now.getDate());
  const all = ctx.cleanTitles(ctx.ICAL.expand(ics, from, new FakeDate(now.getTime() + ctx.WEEK)));
  const evs = [], todos = [];
  for (const e of all) (ctx.isTodoTitle(e.title) ? todos : evs).push(e);
  const ahead = ctx.cleanTitles(ctx.ICAL.expand(ics, from, new FakeDate(from.getTime() + ctx.CD_AHEAD)));
  ctx.events = evs; ctx.todoEvents = todos;
  ctx.cdEvents = ahead.filter((e) => !ctx.isTodoTitle(e.title));
  return { evs, todos };
}
const r6 = (v) => (typeof v === "number" ? Math.round(v * 1e6) / 1e6 : v);

// The month view's grid for the months around now, as monthView() lays it out (h12 and h24 start times)
function now0() { return new FakeDate(); }
function months(now) {
  const res = [];
  for (const k of [-1, 0, 1]) {
    const first = new FakeDate(now.getFullYear(), now.getMonth() + k, 1);
    const mo = ctx.monthView(first.getFullYear(), first.getMonth());
    const g = ctx.monthGrid(first.getFullYear(), first.getMonth());
    res.push({
      year: mo.year, month: mo.month, weeks: mo.weeks, from: g.from.getTime(),
      days: mo.days.filter((d) => d.events.length).map((d) => [d.start, d.inMonth, d.events.map((e) => {
        ctx.h24 = false; const t12 = ctx.shortTime(new FakeDate(e.start));
        ctx.h24 = true; const t24 = ctx.shortTime(new FakeDate(e.start));
        ctx.h24 = false;
        return [e.title, e.start, e.end, e.allDay, e.who ? e.who.slice() : [], t12, t24];
      })])
    });
  }
  return res;
}

// ---------- Cases ----------
const out = { timeZone: process.env.TZ, calendar: {}, todo: {}, todoItems: [], rain: {}, air: {}, light: {}, wmo: [], night: {}, battLeft: [], people: {} };

for (const c of cases.calendar) {
  NOW = localMs(c.now);
  setData(c.weather, c.weatherUpdated, c.air);
  const { evs, todos } = loadCalendar(readText(c.ics));
  const res = {
    events: evs.map((e) => [e.title, e.start, e.end, e.allDay, e.marked]),
    todo: todos.map((e) => [e.title, e.start, e.end, e.desc]),
    countdownPool: ctx.cdEvents.map((e) => [e.title, e.start, e.allDay, e.marked])
  };
  for (const h of [false, true]) {
    ctx.h24 = h;
    const wk = ctx.buildWeek();
    const key = h ? "h24" : "h12";
    const nx = ctx.nextEvent(wk);
    res[key] = {
      today: wk.today,
      up: wk.up.map((e) => e.title),
      days: wk.days.map((d) => ({
        start: d.start,
        label: ctx.dayLabel(d.date, wk.today), short: ctx.shortDay(d.date, wk.today), long: ctx.longDay(d.date, wk.today),
        events: d.events.map((e) => [e.title, ctx.whenLabel(e, wk.now), ctx.rangeLabel(e)]),
        wx: d.wx ? [d.wx.code, d.wx.max, d.wx.min, d.wx.rain] : null
      })),
      cur: wk.cur ? [wk.cur.temp, wk.cur.icon, wk.cur.text] : null,
      hasWx: wk.hasWx,
      next: nx ? [nx.title, ctx.nextKicker(nx, wk), ctx.rangeLabel(nx), ctx.whenLabel(nx, wk.now)] : null
    };
  }
  res.countdowns = {};
  const today = ctx.midnight(new FakeDate());
  for (const mode of ["mark", "allday", "off"]) {
    ctx.cdMode = mode;
    const first = ctx.firstCountdown(today);
    const chips = {};
    for (const lay of ["a", "d"]) {
      ctx.layout = lay;
      let box = null;
      ctx.$ = () => (box = node());
      const shown = ctx.renderCountdowns(today);
      chips[lay] = box.children.map((chip) => {
        const num = chip.children[0], txt = chip.children[1];
        return [num.children[0].text, num.children[1] ? num.children[1].text : null, txt.children[0].text, txt.children[1].text];
      });
      chips[lay + "Shown"] = shown;
    }
    res.countdowns[mode] = { first: first ? [first.title, ctx.cdText(first, today)] : null, chips };
  }
  ctx.cdMode = "mark"; ctx.layout = "a"; ctx.h24 = false;
  // The month view: last month, this month and next, from the whole calendar file
  ctx.calTexts = { fam: readText(c.ics), ppl: [] }; ctx.people = []; ctx.monthCache = {};
  res.months = months(now0());
  out.calendar[c.id] = res;
}

for (const c of cases.todo) {
  NOW = localMs(c.now);
  loadCalendar(readText(c.ics));
  ctx.ticks = {};
  for (const k of Object.keys(c.ticks)) ctx.ticks[k] = localMs(c.ticks[k]);
  ctx.showTodos = c.showTodos;
  ctx.todoReady = true;
  const st = ctx.todoState();
  out.todo[c.id] = {
    open: st.open.map((t) => [t.text, t.key]),
    done: st.done.map((t) => [t.text, t.key, t.at]),
    show: st.show,
    label: ctx.todoLabel(st),
    ticksAfter: Object.keys(ctx.ticks).sort().map((k) => [k, ctx.ticks[k]])
  };
}
ctx.showTodos = true;

for (const s of cases.todoItems) out.todoItems.push(ctx.todoItems(s));

for (const c of cases.rain) {
  NOW = localMs(c.now);
  setData("weather.json", c.updated, false);
  const res = {};
  for (const h of [false, true]) {
    ctx.h24 = h;
    const a = ctx.rainAlert();
    res[h ? "h24" : "h12"] = [a, ctx.shortRain(a)];
  }
  ctx.h24 = false;
  out.rain[c.id] = res;
}

for (const c of cases.air) {
  NOW = localMs(c.now);
  ctx.AIR = readJson(c.file);
  ctx.AIR_UPDATED = c.updated;
  const q = ctx.airQuality();
  out.air[c.id] = q ? [q.aqi, q.cat.name, q.cat.color, r6(q.pm25), r6(q.pm10)] : null;
}

for (const c of cases.light) {
  NOW = localMs(c.now);
  setData(c.weather, null, false);
  const st = ctx.sunTimes();
  const res = { sun: [r6(st.sr), r6(st.ss)], moon: r6(ctx.moonPhase()), layouts: {} };
  for (const lay of "abcdefgh") {
    ctx.layout = lay;
    const s = ctx.lightState();
    res.layouts[lay] = [s.x, s.y];
    if (lay === "a") {
      res.state = [ctx.rgbHex(s.top), ctx.rgbHex(s.bot), r6(s.light), r6(s.warm), r6(s.stars), r6(s.day), s.isSun, r6(s.p), s.sunCol];
    }
  }
  ctx.layout = "a";
  out.light[c.id] = res;
}

for (let code = -1; code <= 100; code++) {
  for (const d of [0, 1, undefined]) { const w = ctx.wmo(code, d); out.wmo.push([code, d === undefined ? null : d, w.icon, w.text]); }
}

for (const [from, to] of cases.night) {
  ctx.nFrom = from; ctx.nTo = to;
  const row = [];
  for (let h = 0; h < 24; h++) row.push(ctx.nightNow(h));
  out.night[from + "-" + to] = row;
}

for (const m of cases.battLeft) out.battLeft.push([m, ctx.battLeft(m)]);

// Same steps as useCalendar() with people: the family calendar and one per person, merged
const P = cases.people;
for (const c of P.calendars) {
  NOW = localMs(c.now);
  const now = new FakeDate(), from = new FakeDate(now.getFullYear(), now.getMonth(), now.getDate());
  const names = c.people.map((p) => p.name);
  const win = (to) => {
    const groups = [{ who: -1, events: c.family ? ctx.cleanTitles(ctx.ICAL.expand(readText(c.family), from, to)) : [] }];
    c.people.forEach((p, i) => groups.push({ who: i, events: p.ics ? ctx.cleanTitles(ctx.ICAL.expand(readText(p.ics), from, to)) : [] }));
    return ctx.mergePeople(groups, names, c.match);
  };
  const all = win(new FakeDate(now.getTime() + ctx.WEEK));
  const ahead = win(new FakeDate(from.getTime() + ctx.CD_AHEAD));
  ctx.calTexts = { fam: c.family ? readText(c.family) : null, ppl: c.people.map((p) => ({ ics: p.ics ? readText(p.ics) : null })) };
  ctx.people = names.map((n) => ({ name: n })); ctx.matchNames = c.match; ctx.monthCache = {};
  const mo = months(now);
  ctx.people = []; ctx.matchNames = true; ctx.calTexts = null;
  out.people[c.id] = {
    months: mo,
    events: all.map((e) => [e.title, e.start, e.end, e.allDay, e.marked, e.who.slice()]),
    countdownPool: ahead.filter((e) => !ctx.isTodoTitle(e.title)).map((e) => [e.title, e.start, e.marked, e.who.slice()])
  };
}
out.people.colors = P.colors.map((a) => ctx.peopleColors(a));
out.people.initials = P.initials.map((n) => ctx.initialOf(n));
out.people.prefix = P.prefix.map((x) => ctx.namePrefix(x[0], x[1]));
out.people.palette = ctx.PEOPLE_COLORS.concat([["max", String(ctx.PEOPLE_MAX)]]);

// Objects one key per line, arrays of plain values on one line, so diffs stay readable
function fmt(v, ind) {
  if (v === null || typeof v !== "object") return JSON.stringify(v === undefined ? null : v);
  const inner = ind + " ";
  if (Array.isArray(v)) {
    if (!v.some((x) => x && typeof x === "object" && !Array.isArray(x))) return JSON.stringify(v);
    return "[\n" + v.map((x) => inner + fmt(x, inner)).join(",\n") + "\n" + ind + "]";
  }
  const keys = Object.keys(v);
  if (!keys.length) return "{}";
  return "{\n" + keys.map((k) => inner + JSON.stringify(k) + ": " + fmt(v[k], inner)).join(",\n") + "\n" + ind + "}";
}
process.stdout.write(fmt(out, "") + "\n");
