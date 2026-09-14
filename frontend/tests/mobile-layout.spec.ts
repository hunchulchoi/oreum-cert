import { expect, test } from '@playwright/test'

test.use({ viewport: { width: 360, height: 800 } })

test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '검수회원' },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
})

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

test('keeps the location-permission modal close control at a 44px touch target', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (_success: PositionCallback, failure: PositionErrorCallback) => failure({ code: 1 } as GeolocationPositionError),
      },
    })
  })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /인증 지점 확인/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()

  const closeButton = page.getByRole('button', { name: '안내 닫기' })
  await expect(closeButton).toBeVisible()
  await expect.poll(async () => (await closeButton.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44)
  await expect.poll(async () => (await closeButton.boundingBox())?.width ?? 0).toBeGreaterThanOrEqual(44)
})

test('keeps the mobile permission preflight within 360px with a usable request action', async ({ page }) => {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /인증 지점 확인/ }).click()

  const dialog = page.getByRole('dialog', { name: '위치 인증 전에 확인해 주세요' })
  const requestButton = dialog.getByRole('button', { name: '위치 권한 요청하기' })
  await expect(dialog).toBeVisible()
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
  await expect.poll(async () => (await requestButton.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44)
})

test('keeps the primary certification action inside a 430px viewport', async ({ page }) => {
  await page.setViewportSize({ width: 430, height: 800 })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))

  await page.goto('/')

  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
  const action = page.getByRole('button', { name: /인증 지점 확인/ })
  await expect(action).toBeVisible()
  const actionBox = await action.boundingBox()
  expect(actionBox?.x).toBeGreaterThanOrEqual(0)
  expect((actionBox?.x ?? 0) + (actionBox?.width ?? 0)).toBeLessThanOrEqual(430)
})

test('keeps denied-permission guidance scrollable in a short landscape viewport', async ({ page }) => {
  await page.setViewportSize({ width: 568, height: 320 })
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'permissions', { configurable: true, value: { query: async () => ({ state: 'denied' }) } })
  })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] } }))

  await page.goto('/')
  await page.getByRole('button', { name: /인증 지점 확인/ }).click()
  const dialog = page.getByRole('dialog', { name: '위치 권한이 필요해요' })
  const panel = dialog.locator('.permission-modal__panel')

  await expect(dialog).toBeVisible()
  await expect.poll(async () => (await panel.boundingBox())?.height ?? 999).toBeLessThanOrEqual(272)
  await expect.poll(() => panel.evaluate(element => element.scrollHeight > element.clientHeight)).toBe(true)
  await expect(dialog.getByRole('button', { name: '안내 닫기' })).toBeVisible()
})
