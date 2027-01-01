// Runs the real script from android/setup-qr/index.html and writes test fixtures for the app:
// QR codes at every version (decoded by ZXing in QrRoundTripTest), the encoder's tables, and the
// page's city search, address check and payload, which must match the app's.
//   node tools/setup-qr/make-fixtures.js          write androidApp/src/test/resources/qr/fixtures.json
//   node tools/setup-qr/make-fixtures.js --check  fail if the file is out of date
"use strict";
const fs = require("fs");
const path = require("path");
const vm = require("vm");

const root = path.join(__dirname, "..", "..");
const html = fs.readFileSync(path.join(root, "setup-qr", "index.html"), "utf8");
const m = /<script>([\s\S]*?)<\/script>/.exec(html);
if (!m) throw new Error("no script in setup-qr/index.html");
const ctx = { unescape, encodeURIComponent, JSON, Math };
vm.createContext(ctx);
vm.runInContext(m[1] + "\n;this.ClockWallQr = ClockWallQr; this.Setup = Setup; this.CITIES = CITIES;", ctx);
const { ClockWallQr, Setup, CITIES } = ctx;

// Only made-up addresses: never a real iCal link.
const FAKE = "https://calendar.google.com/calendar/ical/wall.test%40example.com/private-00000000000000000000000000000000/basic.ics";

function pack(qr) {
  return qr.modules.map(row => {
    let s = "";
    for (let x = 0; x < row.length; x += 4) {
      let v = 0;
      for (let k = 0; k < 4; k++) v = (v << 1) | (row[x + k] ? 1 : 0);
      s += v.toString(16);
    }
    return s;
  });
}
function code(text) {
  const qr = ClockWallQr.encode(text);
  return { text, version: qr.version, mask: qr.mask, size: qr.size, rows: pack(qr) };
}

// Sample payloads, as the page makes them.
const samples = [
  Setup.payload(FAKE, { lat: 12.9716, lon: 77.5946, place: "Bengaluru" }),
  Setup.payload(FAKE, null),
  Setup.payload("", { lat: -23.5505, lon: -46.6333, place: "São Paulo" }),
  Setup.payload("", { lat: 51.50742, lon: -0.12777, place: "" }),
  Setup.payload(FAKE.replace("basic.ics", "basic.ics?ctz=Asia%2FKolkata"), { lat: 40.7128, lon: -74.006, place: "Home — New York" }),
  // With people (colour per person): made-up names and links only.
  Setup.payload(FAKE, { lat: 12.9716, lon: 77.5946, place: "Bengaluru" }, [
    { name: "Alex", ical: FAKE.replace("wall.test", "alex.test").replace(/private-0+/, "private-11111111111111111111111111111111") },
    { name: "Sam \"Jr\"", ical: FAKE.replace("wall.test", "sam.test").replace(/private-0+/, "private-22222222222222222222222222222222") },
  ]),
  Setup.payload("", null, [{ name: "Jamie", ical: FAKE.replace("wall.test", "jamie.test") }]),
];

// The longest text that fits each version, so every version (1-40) and the 8/16-bit length switch are covered.
const alphabet = "ClockWall-setup-QR 0123456789 abcdefghijklmnopqrstuvwxyz ☀️ é ";
function textOf(n) { let s = ""; for (let i = 0; s.length < n; i++) s += alphabet[i % alphabet.length]; return s.slice(0, n); }
function bytes(s) { return Buffer.byteLength(s, "utf8"); }
const perVersion = [];
let n = 1;
for (let v = 1; v <= 40; v++) {
  while (true) {
    const t = textOf(n + 1);
    let ver;
    try { ver = ClockWallQr.encode(t).version; } catch (e) { ver = 41; }
    if (ver > v) break;
    n++;
  }
  const t = textOf(n);
  perVersion.push(code(t));
  if (ClockWallQr.encode(t).version !== v) throw new Error("version " + v + " not reached");
  n++;
}

const queries = ["ben", "BENG", "sao", "bogota", "york", "united", "an", "  pune ", "zzz", "", "india"];
const urls = [
  FAKE,
  FAKE.replace("https://", "http://"),
  FAKE.replace("calendar.google.com", "calendar.google.com.evil.test"),
  FAKE.replace("calendar.google.com", "calendar.google.com:443"),
  FAKE.replace("calendar.google.com", "calendar.google.com:8443"),
  FAKE.replace("%40", "@"),
  "https://user:pw@calendar.google.com/calendar/ical/x/basic.ics",
  "https://calendar.google.com/calendar/embed?src=x",
  "https://calendar.google.com/calendar/ical/x/basic.ics?ctz=Asia%2FKolkata",
  "HTTPS://CALENDAR.GOOGLE.COM/calendar/ical/x/basic.ics",
  "https://calendar.google.com/calendar/ical/x/basic.ics#frag",
  "https://calendar.google.com/calendar/ical/x/basic.ics extra",
];

const out = {
  _about: "Made by tools/setup-qr/make-fixtures.js from android/setup-qr/index.html. Do not edit.",
  tables: { ecc: ClockWallQr.ECC_CODEWORDS_PER_BLOCK, blocks: ClockWallQr.NUM_ERROR_CORRECTION_BLOCKS },
  cities: CITIES,
  search: queries.map(q => ({ q, names: Setup.search(q, 8).map(c => c[0]) })),
  calendarUrls: urls.map(u => ({ url: u, ok: Setup.isCalendarUrl(u) })),
  samples: samples.map(code),
  perVersion,
};
const text = JSON.stringify(out, null, 1) + "\n";
const file = path.join(root, "androidApp", "src", "test", "resources", "qr", "fixtures.json");
if (process.argv.includes("--check")) {
  if (!fs.existsSync(file) || fs.readFileSync(file, "utf8") !== text) {
    console.error("qr/fixtures.json is out of date: run node tools/setup-qr/make-fixtures.js");
    process.exit(1);
  }
  console.log("qr/fixtures.json is up to date");
} else {
  fs.writeFileSync(file, text);
  console.log("wrote", path.relative(root, file), (text.length / 1024).toFixed(0) + " KB;",
    "versions", perVersion.map(p => p.version).join(","), "; sample versions", out.samples.map(s => s.version).join(","),
    "; max bytes v40", bytes(perVersion[39].text));
}
