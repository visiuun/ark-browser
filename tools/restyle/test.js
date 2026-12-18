// node tools/restyle/test.js: checks the colour maths of Customize site.
const path = require("path"), assets = path.join(__dirname, "../../app/src/main/assets/ark/");
globalThis.__arkRestyle = {};
require(assets + "restyle-zen.js"); require(assets + "restyle-match.js");
const R = globalThis.__arkRestyle;
const h = (...c) => c.map(v => v.toString(16).padStart(2, "0")).join("");
const roles = {
  canvas: "ffffff", ground: "ffffff", surfaces: ["f6f8fa", "eff2f5"], text: "1f2328", quiet: "59636e", line: "d1d9e0", accent: "0969da",
  pairs: [...["1f2328", "59636e", "0969da", "1a7f37", "d1242f", "9a6700"].map(t => [t, "ffffff", 0]), ["1f2328", "f6f8fa", 0], ["59636e", "f6f8fa", 0], ["0969da", "ddf4ff", 0], ["ffffff", "1f883d", 0]],
};
const steps = [h(8, 8, 10), h(13, 13, 16), h(17, 17, 21), h(25, 25, 31), h(32, 32, 39)];
const app = { light: false, ground: "000000", raised: steps, lifted: steps, line: [h(24, 24, 29), h(40, 40, 48)], text: [h(244, 244, 245), h(161, 161, 170), h(113, 113, 122)], accent: h(217, 58, 67) };
const p = R.plan(roles, app, { strength: 1, colours: 1 });
let bad = 0;
const is = (what, got, want, slack = 0) => {
  const off = Math.max(...R.rgbOf(got).map((v, i) => Math.abs(v - R.rgbOf(want)[i])));
  if (off > slack) bad++;
  console.log((off > slack ? "FAIL " : "ok   ") + what + " " + got + (got === want ? "" : " (want " + want + ")"));
};
for (const [c, u, want] of [["ffffff", "b", "000000"], ["ffffff", "t", "f9f9fa"], ["f6f8fa", "b", "0d0d10"], ["eff2f5", "b", "19191f"], ["1f2328", "t", "f4f4f5"], ["59636e", "t", "a1a1aa"],
  ["0969da", "b", "d93a43"], ["0969da", "t", "e7494f"], ["1a7f37", "t", "65b873"], ["ddf4ff", "b", "2b1312"]]) is(c + " " + u, R.hexOf(p.map(u, R.rgbOf(c), 1)), want);
// Tint and invert: nothing at strength 0, white and black trade places, a readable text stays readable.
const z = (o) => R.tinter({ hue: 30, delta: 55, saturation: 0.5, brightness: 0.5, strength: 0.25, tint: false, invert: false, ...o });
is("no tint", R.hexOf(z({ tint: true, strength: 0 }).map([17, 119, 204])), "1177cc", 1);
is("invert white", R.hexOf(z({ invert: true }).map([255, 255, 255])), "0f0f0f");
is("invert black", R.hexOf(z({ invert: true }).map([0, 0, 0])), "ffffff");
const t = z({ tint: true, invert: true });
if (R.contrast(t.map([31, 35, 40]), t.map([255, 255, 255])) < 4.5) { bad++; console.log("FAIL tinted text is unreadable"); }
// Every measured pair is readable in light and dark themes, at either end.
const light = { light: true, ground: "fff8f7", raised: ["fff0f0", "fbeaea", "f5e4e4", "f0dede"], lifted: ["ffffff"], line: ["d8c2c2", "857373"], text: ["221a1a", "524343", "857373"], accent: "9c4048" };
const darkPage = { canvas: "0d1117", ground: "0d1117", surfaces: ["161b22", "21262d"], text: "e6edf3", quiet: "8b949e", line: "30363d", accent: "58a6ff", pairs: [["e6edf3", "0d1117", 0], ["8b949e", "161b22", 0], ["58a6ff", "0d1117", 0], ["ffffff", "238636", 0]] };
for (const [n, r] of [["light page", roles], ["dark page", darkPage]]) for (const [m, a] of [["light theme", light], ["dark theme", app]]) {
  const q = R.plan(r, a, {});
  for (const [x, b, ty] of r.pairs) {
    const k = R.contrast(q.map("t", R.rgbOf(x), 1), q.map("b", R.rgbOf(b), 1));
    if (k < (ty ? 3 : 4.5) - 0.01) { bad++; console.log(`FAIL ${n}, ${m}: ${x} on ${b} is ${k.toFixed(2)}`); }
  }
}
console.log(bad ? bad + " failed" : "all good"); process.exit(bad ? 1 : 0);
