// Capture actual demo screens. Start scripts/group-demo.sh first (demo profile).
// This reads the local demo and clicks preview/navigation buttons; it changes no records.
const path = require('node:path');
const { chromium } = require('playwright');

async function main() {
  const browser = await chromium.launch({ headless: true,
    ...(process.env.CHROME_PATH ? { executablePath: process.env.CHROME_PATH } : {}) });
  try {
    const page = await browser.newPage({ viewport: { width: 760, height: 1000 }, deviceScaleFactor: 2 });
    async function login(username, password, route) {
      const response = await page.request.post('http://localhost:8080/auth/login', { data: { username, password } });
      if (!response.ok()) throw new Error(`Demo login failed for ${username}: ${response.status()}`);
      const { accessToken } = await response.json();
      await page.goto('http://localhost:3000/login');
      await page.evaluate(({ accessToken, username }) => {
        localStorage.setItem('token', accessToken);
        localStorage.setItem('username', username);
      }, { accessToken, username });
      await page.goto(`http://localhost:3000${route}`);
      await page.waitForLoadState('networkidle');
    }
    async function capture(name, selector, height, topOffset = 0) {
      // Crop in document coordinates at scroll zero so the sticky nav cannot cover the excerpt.
      await page.evaluate(() => window.scrollTo({ top: 0, behavior: 'instant' }));
      const box = await page.locator(selector).first().boundingBox();
      await page.screenshot({ path: path.join(__dirname, 'assets', `${name}.png`), fullPage: true,
        clip: { x: box.x, y: box.y + topOffset, width: box.width, height } });
    }
    await login('demo_staff', 'rescue123', '/rescue/manage');
    await page.getByRole('button', { name: 'Preview matches for STEAK' }).click();
    await page.getByText('maya', { exact: true }).first().waitFor();
    await capture('rescue', '.rescue-table', 230, -42);

    await login('host_alex', 'rescue123', '/group-dining/DEMO26');
    await page.getByRole('button', { name: /Shared Cart & Split Bill/ }).click();
    await capture('group', '.contamination-banner', 250);

    await login('audit_staff', 'audit123', '/allergen-audit');
    await page.getByRole('button', { name: 'Open QUINOA SALAD', exact: true }).click();
    await page.getByLabel('Audit of QUINOA SALAD').waitFor();
    await page.waitForTimeout(600); // Wait for the page's smooth-scroll animation before taking a document crop.
    await capture('audit', '.audit-finding', 250, -45);
    console.log('Captured three actual demo UI excerpts in assets/.');
  } finally {
    await browser.close();
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
