// Copies the shared content the app needs from the website's source (so both always match).
// Usage: node --experimental-strip-types scripts/export-content.mjs <path-to-website-source> <xoolo|appkena>
// Writes app/src/<app>/assets/content.json (Xoolo🔥 from Sariya's site, Appkena from Deeqo's). Lists are copied in their original order (never reordered),
// and text is copied exactly as written (Somali spelling included).
import fs from 'node:fs';
import path from 'node:path';
const web = path.resolve(process.argv[2] || '../sariya');
const imp = (p) => import(path.join(web, 'src/shared', p));
const { DAILY_QS } = await imp('couple.ts');
const L = await imp('lounge-content.ts');
const C = await imp('caawa-content.ts');
const { JL_QUESTIONS, JL_EDITION } = await imp('games/jeclaan.ts');
const { GAMES } = await imp('catalog.ts');
const src = fs.readFileSync(path.join(web, 'src/client/art/stickers.tsx'), 'utf8');
const stickers = {};
for (const m of src.matchAll(/\{\s*id:\s*'([a-z0-9_-]+)',\s*name:\s*'((?:[^'\\]|\\.)*)',\s*cat:\s*'([^']+)'/g)) stickers[m[1]] = { name: m[2].replace(/\\'/g, "'"), cat: m[3] };
const want = ['deep', 'mindmatch', 'readmind', 'hotseat', 'wyrhot', 'jeclaan', 'ludo', 'n_ama', 'n_qiro', 'n_intee', 'n_haddii', 'n_shan', 'n_weligaa', 'n_hal', 'n_cod'];
const games = {};
for (const g of GAMES) if (want.includes(g.id)) games[g.id] = { name: g.name, emoji: g.emoji, tagline: g.tagline, how: g.how, theme: g.theme };
const out = {
  dailyQuestions: DAILY_QS, stickers, games,
  lounge: { deep: L.DEEP, match: L.MATCH, mind: L.MIND, seat: L.SEAT },
  caawa: { ama: C.AMA, qiro: C.QIRO, samee: C.SAMEE, intee: C.INTEE, haddii: C.HADDII, shan: C.SHAN, weligaa: C.WELIGAA, hal: C.HAL, cod: C.COD },
  jeclaan: { questions: JL_QUESTIONS, edition: JL_EDITION },
};
const dest = path.resolve(path.dirname(new URL(import.meta.url).pathname), `../app/src/${process.argv[3] || 'xoolo'}/assets/content.json`);
fs.writeFileSync(dest, JSON.stringify(out));
console.log(`questions ${DAILY_QS.length}, stickers ${Object.keys(stickers).length}, games ${Object.keys(games).length}, hal ${C.HAL.length}, jl ${JL_QUESTIONS.length} → ${dest}`);
