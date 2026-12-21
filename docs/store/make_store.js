// Renders the store kit from docs/store/icon.svg and docs/screenshots/.
// Usage (needs Playwright and the Roboto font): node docs/store/make_store.js "$PWD"
// The legacy launcher icons go to the temp folder as PNGs: see docs/store/listing.md for the
// one-line conversion into app/src/main/res/mipmap-*/ as WebP.
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
const repo = process.argv[2];
const svg = fs.readFileSync(path.join(repo, 'docs/store/icon.svg'), 'utf8');
const shot = (f) => 'data:image/png;base64,' + fs.readFileSync(path.join(repo, 'docs/screenshots', f)).toString('base64');
// The visible part of an adaptive icon is its middle 72 of 108 units.
const visible = (px, radius) => `<div style="width:${px}px;height:${px}px;overflow:hidden;border-radius:${radius}">${svg
  .replace('width="108" height="108"', `width="${px * 1.5}" height="${px * 1.5}" style="margin:${-px / 4}px;display:block"`)}</div>`;
const FONT = `font-family: Roboto, 'Noto Sans', system-ui, sans-serif;`;
(async () => {
  const b = await chromium.launch();
  async function render(html, w, h, out) {
    const p = await b.newPage({ viewport: { width: w, height: h }, deviceScaleFactor: 1 });
    await p.setContent(`<html><body style="margin:0;${FONT}">${html}</body></html>`);
    await p.screenshot({ path: out, omitBackground: true }); await p.close();
  }
  // Legacy launcher icons (Android 7 has no adaptive icons). PNG here, converted to WebP after.
  for (const [d, px] of [['mdpi', 48], ['hdpi', 72], ['xhdpi', 96], ['xxhdpi', 144], ['xxxhdpi', 192]]) {
    await render(visible(px, '22%'), px, px, path.join(require('os').tmpdir(), `ic_launcher_${d}.png`));
    await render(visible(px, '50%'), px, px, path.join(require('os').tmpdir(), `ic_launcher_round_${d}.png`));
  }
  // Play Store icon: 512x512, full square (Play rounds the corners itself).
  await render(visible(512, '0'), 512, 512, path.join(repo, 'docs/store/play-icon-512.png'));
  // Feature graphic: 1024x500.
  await render(`
    <div style="width:1024px;height:500px;background:#F2603D;position:relative;overflow:hidden">
      <div style="position:absolute;left:64px;top:96px">${visible(120, '28px').replace('border-radius:28px', 'border-radius:28px;box-shadow:0 8px 24px rgba(0,0,0,.18)')}</div>
      <div style="position:absolute;left:64px;top:248px;color:#fff;font-size:76px;font-weight:700;letter-spacing:-1px">Guri Canvas</div>
      <div style="position:absolute;left:66px;top:348px;width:520px;color:#FFF1E8;font-size:32px;line-height:1.3">Draw together, live,<br>with friends and family</div>
      <div style="position:absolute;right:72px;top:56px;width:300px;height:640px;border-radius:40px;background:#2B2640;padding:12px;box-sizing:border-box;transform:rotate(6deg);box-shadow:0 20px 40px rgba(0,0,0,.25)">
        <img src="${shot('07_canvas.png')}" style="width:100%;border-radius:30px;display:block">
      </div>
    </div>`, 1024, 500, path.join(repo, 'docs/store/feature-graphic-1024x500.png'));
  // Phone screenshots for the listing: 1080x1920 (9:16), caption on top.
  const shots = [
    ['07_canvas.png', 'Draw together, live'],
    ['17_lobby_invite.png', 'Invite with a link or QR code'],
    ['19_game_guessing.png', 'Play Guess the drawing'],
    ['08_canvas_chat.png', 'Chat while you draw'],
    ['12_canvas_dark.png', 'Dark mode included'],
    ['15_lobby_participant_menu.png', 'Report or block anyone'],
  ];
  for (const [i, [f, caption]] of shots.entries()) {
    await render(`
      <div style="width:1080px;height:1920px;background:#FFF8F0;position:relative;overflow:hidden">
        <div style="position:absolute;top:96px;left:80px;right:80px;text-align:center;color:#2B2640;font-size:68px;font-weight:700;line-height:1.15;text-wrap:balance">${caption}</div>
        <div style="position:absolute;top:340px;left:140px;width:800px;border-radius:56px;background:#2B2640;padding:18px;box-shadow:0 24px 60px rgba(43,38,64,.22)">
          <img src="${shot(f)}" style="width:100%;border-radius:40px;display:block">
        </div>
      </div>`, 1080, 1920, path.join(repo, `docs/store/screenshot-${i + 1}.png`));
  }
  await b.close();
})();
