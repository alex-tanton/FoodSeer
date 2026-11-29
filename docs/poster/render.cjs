// Run: npm install && npm run render
// Set CHROME_PATH to an installed Chrome, or run: npx playwright install chromium
// Edit poster-data.json to replace the video placeholder and generate its QR code.
const fs = require('node:fs/promises');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { chromium } = require('playwright');
const QRCode = require('qrcode');

async function main() {
  const data = JSON.parse(await fs.readFile(path.join(__dirname, 'poster-data.json'), 'utf8'));
  for (const field of ['repository', 'discussion', 'walkthrough']) {
    if (!data[field]) continue;
    const url = new URL(data[field]);
    if (url.protocol !== 'https:') throw new Error(`${field} must use an HTTPS URL`);
    await fs.writeFile(path.join(__dirname, 'assets', `qr-${field}.svg`),
      await QRCode.toString(data[field], { type: 'svg', margin: 4, errorCorrectionLevel: 'M',
        color: { dark: '#112f26', light: '#ffffff' } }));
  }
  const browser = await chromium.launch({ headless: true,
    ...(process.env.CHROME_PATH ? { executablePath: process.env.CHROME_PATH } : {}) });
  try {
    const page = await browser.newPage({ viewport: { width: 816, height: 1056 }, deviceScaleFactor: 2 });
    await page.goto(pathToFileURL(path.join(__dirname, 'poster.html')).href);
    await page.evaluate((data) => {
      document.querySelectorAll('[data-group]').forEach(el => { el.textContent = data.group; });
      document.querySelector('[data-members]').textContent = data.members.join('  ·  ');
      for (const field of ['repository', 'discussion', 'walkthrough']) {
        const container = document.querySelector(`[data-link="${field}"]`);
        if (!data[field]) {
          container.querySelector('.url').textContent = data.walkthrough_placeholder;
          continue;
        }
        const a = container.querySelector('a');
        a.href = data[field];
        container.querySelector('.url').textContent = data[field];
        const img = document.createElement('img');
        img.src = `assets/qr-${field}.svg`;
        img.alt = `${field} QR code`;
        img.className = 'qr';
        container.querySelector('.qr-placeholder, .qr').replaceWith(img);
        if (field === 'walkthrough') {
          container.classList.remove('video-placeholder');
          container.querySelector('.link-note').textContent = '2–5 minute feature demo';
        }
      }
    }, data);
    await page.evaluate(() => document.fonts.ready);
    await page.locator('img').evaluateAll(imgs => Promise.all(imgs.map(img => img.decode())));
    const layout = await page.evaluate(() => {
      const sheet = document.querySelector('.sheet').getBoundingClientRect();
      const overflow = [...document.querySelectorAll('.sheet > *, .column, .milestone-column, .link-card')]
        .filter(el => el.scrollHeight > el.clientHeight + 1)
        .map(el => el.className);
      return { width: sheet.width, height: sheet.height, overflow };
    });
    if (layout.overflow.length) throw new Error(`Content overflow: ${layout.overflow.join(', ')}`);
    if (layout.width !== 816 || layout.height !== 1056) throw new Error('Poster must be US Letter at 96 CSS pixels/inch');
    await page.emulateMedia({ media: 'print' });
    await page.pdf({ path: path.join(__dirname, 'foodseer-poster.pdf'), preferCSSPageSize: true,
      printBackground: true, displayHeaderFooter: false, tagged: true });
    await page.screenshot({ path: path.join(__dirname, 'foodseer-poster.png'), fullPage: true });
    console.log(JSON.stringify({ ...layout, video: data.walkthrough ? 'QR generated' : 'placeholder (requested)',
      pdf: 'foodseer-poster.pdf', preview: 'foodseer-poster.png' }, null, 2));
  } finally {
    await browser.close();
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
