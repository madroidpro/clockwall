// Writes the made-up Open-Meteo weather and air-quality files used by the parity tests.
// The values are chosen by hand so the rain alert and AQI rules each get exercised.
// Run: node make-fixtures.js   (only needed if you change the cases below)
"use strict";
const fs = require("fs");
const path = require("path");

const OUT = path.join(__dirname, "../../shared/src/commonTest/resources/parity");
const pad = (n) => String(n).padStart(2, "0");
const day = (d) => `2026-03-${pad(d)}`;
const hour = (d, h) => `${day(d)}T${pad(h)}:00`;

// ---------- Weather: 5 to 15 March 2026 ----------
const days = [];
for (let d = 5; d <= 15; d++) days.push(d);

const times = [], prob = [], amount = [];
for (const d of days) {
  for (let h = 0; h < 24; h++) {
    times.push(hour(d, h));
    prob.push((d * 7 + h * 3) % 21);          // a dry background, 0 to 20%
    amount.push(0);
  }
}
function set(d, h, p, mm) {
  const i = times.indexOf(hour(d, h));
  prob[i] = p;
  if (mm !== undefined) amount[i] = mm;
}
set(6, 7, 40);                                  // "possible" early on the 6th
set(6, 15, 60); set(6, 16, 75); set(6, 17, 55); // "likely" block in the afternoon
set(7, 8, 20, 0.6);                             // raining by amount, not by chance
set(9, 11, 50);                                 // a single "likely" hour
set(9, 21, 65); set(9, 22, 70); set(9, 23, 65); set(10, 0, 60); set(10, 1, 55); // across midnight
set(10, 20, 35); set(10, 22, 35);               // two equal "possible" hours: the first wins
set(11, 11, 49); set(11, 12, 30);               // just under "likely"
for (const h of [10, 11, 12]) set(8, h, null);  // gaps in the forecast

const weather = {
  latitude: 12.97, longitude: 77.59, timezone: "Asia/Kolkata",
  current: { time: "2026-03-06T08:00", temperature_2m: 27.5, weather_code: 2, is_day: 1 },
  hourly: { time: times, precipitation_probability: prob, precipitation: amount },
  daily: {
    time: days.map(day),
    weather_code: [0, 1, 2, 3, 45, 61, 65, 80, 95, 71, 3],
    temperature_2m_max: [31.5, 32.5, 30.4, 29.6, 28.5, 27.49, 26.5, 30, 31, 29, 28],
    temperature_2m_min: [18.5, 19.5, -2.5, -0.5, 17.2, 16.8, 18, 19, 20, 18, 17],
    precipitation_probability_max: [5, 75, 20, null, 50, 70, 35, 49, 10, 0, 12],
    sunrise: days.map((d) => `${day(d)}T06:${pad(36 - d)}`),
    sunset: days.map((d) => `${day(d)}T18:${pad(20 + d)}`)
  }
};
fs.writeFileSync(path.join(OUT, "weather.json"), JSON.stringify(weather, null, 1) + "\n");

// ---------- Air quality: 8 and 9 March 2026, hourly PM2.5 and PM10 ----------
const aTimes = [], pm25 = [], pm10 = [];
for (const d of [8, 9]) {
  for (let h = 0; h < 24; h++) {
    const i = aTimes.length;
    aTimes.push(hour(d, h));
    pm25.push(i % 11 === 5 ? null : Math.round((18 + i * 3.7) * 10) / 10);
    pm10.push(i % 13 === 7 ? null : Math.round((35 + i * 9.3) * 10) / 10);
  }
}
const air = { latitude: 12.97, longitude: 77.59, hourly: { time: aTimes, pm2_5: pm25, pm10: pm10 } };
fs.writeFileSync(path.join(OUT, "air.json"), JSON.stringify(air, null, 1) + "\n");

// Too few readings for a 24-hour average (the rule needs 16)
const sparse = { hourly: { time: aTimes.slice(0, 12), pm2_5: pm25.slice(0, 12), pm10: null } };
fs.writeFileSync(path.join(OUT, "air-sparse.json"), JSON.stringify(sparse, null, 1) + "\n");
console.log("Wrote weather.json, air.json and air-sparse.json");
