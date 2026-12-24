/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
// check_panel_blanks.js <panel folder>...: no text of the game may reach the second screen with a raw {blank}.
// Reads the datos-<language>.js that the app generates and passes every description through the panel's own textoJuego.
const fs = require("fs"), path = require("path"), vm = require("vm");
const src = fs.readFileSync(path.join(__dirname, "../panel-web/panel.js"), "utf8");
const toma = n => { const i = src.indexOf(`function ${n}(`); if (i < 0) return ""; return src.slice(i, src.indexOf("\n}", i) + 2) + "\n"; };
const ctx = { STATS: {} }; vm.createContext(ctx); vm.runInContext(toma("sinHuecos") + toma("textoJuego"), ctx);
let bad = 0, all = 0;
for (const dir of process.argv.slice(2)) for (const f of fs.readdirSync(dir).filter(x => /^datos-\w+\.js$/.test(x))) {
  const visto = new Set(), ve = v => { if (typeof v === "string") visto.add(v); else if (v && typeof v === "object") Object.values(v).forEach(ve); };
  const c = {}; vm.createContext(c); vm.runInContext(fs.readFileSync(path.join(dir, f), "utf8").replace(/^(const|let) /gm, "var "), c); ve(Object.values(c));
  for (const t of visto) { all++; const r = ctx.textoJuego(t); if (/[{}]/.test(r)) { if (bad++ < 12) console.log(`${dir}/${f}: ${r.slice(0, 110)}`); } }
}
const pide = (a, b) => { const r = ctx.textoJuego(a); if (r !== b) { bad++; console.log(`expected "${b}", got "${r}"`); } };
pide("¡Le chiflan los gatitos! Sobre todo {buddyname}.", "¡Le chiflan los gatitos!");
pide("{he} jump", "Jump");
pide("Gain {v0} mana. Lose 1.", "Gain X mana. Lose 1.");
pide("Its damage = charges ({aux}). Gains 1.", "Its damage = charges. Gains 1.");
pide("- {str_aux_passive_name} -\r\n {str_aux_passive_desc}", "");
pide("Avanza. Se levanta.", "Avanza. Se levanta.");
console.log(`${all} texts, ${bad} wrong`); process.exit(bad ? 1 : 0);
