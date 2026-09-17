import { expect, test, type Page } from '@playwright/test'

async function mockBase(page: Page) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
  }))
}

for (const viewport of [{ width: 1280, height: 900 }, { width: 390, height: 844 }]) {
  test(`header tagline stays readable and the search field is large at ${viewport.width}px`, async ({ page }) => {
    await mockBase(page)
    await page.setViewportSize(viewport)
    await page.goto('/')

    const tagline = page.locator('.header p').first()
    await expect(tagline).toBeVisible()
    const taglineSize = await tagline.evaluate(el => parseFloat(getComputedStyle(el).fontSize))
    expect(taglineSize).toBeGreaterThanOrEqual(15)
    const taglineColor = await tagline.evaluate(el => getComputedStyle(el).color)
    expect(taglineColor).not.toBe('rgb(169, 171, 173)')

    await page.goto('/#explore')
    const search = page.locator('#oreum-search')
    await expect(search).toHaveAttribute('type', 'search')
    const box = await search.boundingBox()
    expect(box?.height ?? 0).toBeGreaterThanOrEqual(52)
    const searchSize = await search.evaluate(el => parseFloat(getComputedStyle(el).fontSize))
    expect(searchSize).toBeGreaterThanOrEqual(16)
  })
}
