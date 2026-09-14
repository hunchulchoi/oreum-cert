import { expect, test, type Page } from '@playwright/test'

const OREUM = { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }

async function stubApp(page: Page) {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { oreum: OREUM, mapLocation: { latitude: 33.52, longitude: 126.83, label: '정상', radiusMeters: 100 } },
  }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } } }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
}

test('serves Korean product metadata without disabling browser zoom', async ({ page, request }) => {
  const response = await request.get('/')
  const html = await response.text()
  expect(html).toContain('<html lang="ko">')
  expect(html).toContain('<title>OREUM CERT | 제주 오름 현장 인증</title>')
  expect(html).toContain('name="description"')

  await stubApp(page)
  await page.goto('/')
  await expect(page.locator('html')).toHaveAttribute('lang', 'ko')
  const viewport = await page.locator('meta[name="viewport"]').getAttribute('content')
  expect(viewport).toContain('width=device-width')
  expect(viewport).toContain('initial-scale=1')
  expect(viewport).not.toMatch(/maximum-scale|user-scalable\s*=\s*no/i)
  await expect(page.locator('meta[name="description"]')).toHaveAttribute('content', /오름.*인증/)
  await expect(page).toHaveTitle('오름 인증 | OREUM CERT')
})

test('uses the device-width layout viewport on mobile', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await stubApp(page)
  await page.goto('/')

  expect(await page.evaluate(() => ({ innerWidth: window.innerWidth, clientWidth: document.documentElement.clientWidth }))).toEqual({
    innerWidth: 390,
    clientWidth: 390,
  })
})
