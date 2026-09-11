import { expect, test } from '@playwright/test'

test.use({ viewport: { width: 360, height: 800 } })

test('keeps the location controls inside a 360px viewport with a 44px touch target', async ({ page }) => {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))

  await page.goto('/')

  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
  const locationButton = page.getByRole('button', { name: /내 위치/ })
  await expect(locationButton).toBeVisible()
  await expect.poll(async () => (await locationButton.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44)
})
