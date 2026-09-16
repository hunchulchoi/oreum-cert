import { expect, test } from '@playwright/test'

test.use({ viewport: { width: 360, height: 800 } })

test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
})

test('keeps the location controls inside a 360px viewport with a 44px touch target', async ({ page }) => {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))

  await page.goto('/')

  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
  const locationButton = page.getByRole('button', { name: 'GPS 위치 확인 시작' })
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
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()

  const closeButton = page.getByRole('button', { name: '안내 닫기' })
  await expect(closeButton).toBeVisible()
  await expect.poll(async () => (await closeButton.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44)
  await expect.poll(async () => (await closeButton.boundingBox())?.width ?? 0).toBeGreaterThanOrEqual(44)
})

test('keeps the mobile permission preflight within 360px with a usable request action', async ({ page }) => {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()

  const dialog = page.getByRole('dialog', { name: '데모 위치 판정 전에 확인해 주세요' })
  const requestButton = dialog.getByRole('button', { name: '위치 권한 요청하기' })
  await expect(dialog).toBeVisible()
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
  await expect.poll(async () => (await requestButton.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44)
})

test('keeps the primary certification action inside a 430px viewport', async ({ page }) => {
  await page.setViewportSize({ width: 430, height: 800 })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))

  await page.goto('/')

  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
  const action = page.getByRole('button', { name: /GPS 위치 확인 시작/ })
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
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] } }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  const dialog = page.getByRole('dialog', { name: '위치 권한이 필요해요' })
  const panel = dialog.locator('.permission-modal__panel')

  await expect(dialog).toBeVisible()
  await expect.poll(async () => (await panel.boundingBox())?.height ?? 999).toBeLessThanOrEqual(272)
  await expect.poll(() => panel.evaluate(element => element.scrollHeight > element.clientHeight)).toBe(true)
  await expect(dialog.getByRole('button', { name: '안내 닫기' })).toBeVisible()
})

for (const width of [360, 390, 430, 768]) {
  test(`separates the oreum summary and compass at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 1000 })
    await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
      json: { items: [{ id: 'oreum-1', name: '아주 긴 이름을 가진 검수용 오름입니다', region: '제주특별자치도', difficulty: '보통', synthetic: true, altitudeMeters: 123, summary: '긴 이름과 설명에서도 카드와 나침반이 서로 가리지 않아야 합니다.' }] },
    }))

    await page.goto('/')

    const card = page.locator('.oreum-record')
    const dial = page.locator('.dial')
    const cardBox = await card.boundingBox()
    const dialBox = await dial.boundingBox()
    expect(cardBox).not.toBeNull()
    expect(dialBox).not.toBeNull()
    expect((cardBox?.y ?? 0) + (cardBox?.height ?? 0)).toBeLessThanOrEqual(dialBox?.y ?? 0)
    expect(dialBox?.x ?? -1).toBeGreaterThanOrEqual(0)
    expect((dialBox?.x ?? 0) + (dialBox?.width ?? 0)).toBeLessThanOrEqual(width)
    await expect(card.getByRole('heading', { name: '아주 긴 이름을 가진 검수용 오름입니다' })).toBeVisible()
    await expect(dial.getByText('N', { exact: true })).toBeVisible()
    await expect(dial.getByText('데모 판정 기준')).toBeVisible()
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
  })
}

test('keeps the card and compass separate with enlarged text', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 1000 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => success({
          coords: { latitude: 33.52, longitude: 126.83, accuracy: 10 },
          timestamp: Date.now(),
        } as GeolocationPosition),
      },
    })
  })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '아주 긴 이름을 가진 검수용 오름입니다', region: '제주특별자치도', difficulty: '보통', synthetic: true, altitudeMeters: 123, summary: '긴 이름과 설명에서도 카드와 나침반이 서로 가리지 않아야 합니다.' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
  await page.goto('/')
  await page.evaluate(() => { document.body.style.zoom = '1.5' })
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.locator('.target b')).toHaveText('20m')

  const cardBox = await page.locator('.oreum-record').boundingBox()
  const dialBox = await page.locator('.dial').boundingBox()
  expect((cardBox?.y ?? 0) + (cardBox?.height ?? 0)).toBeLessThanOrEqual(dialBox?.y ?? 0)
  const mountainBox = await page.locator('.mountain').boundingBox()
  const targetBox = await page.locator('.target').boundingBox()
  const radiusBox = await page.locator('.radius').boundingBox()
  const distanceBox = await page.locator('.target b').boundingBox()
  const southBox = await page.locator('.south').boundingBox()
  const overlaps = (left: NonNullable<typeof mountainBox>, right: NonNullable<typeof mountainBox>) =>
    left.x < right.x + right.width && left.x + left.width > right.x
      && left.y < right.y + right.height && left.y + left.height > right.y
  expect(mountainBox).not.toBeNull()
  expect(targetBox).not.toBeNull()
  expect(radiusBox).not.toBeNull()
  expect(distanceBox).not.toBeNull()
  expect(southBox).not.toBeNull()
  expect(overlaps(mountainBox!, targetBox!)).toBe(false)
  expect(overlaps(mountainBox!, radiusBox!)).toBe(false)
  expect(overlaps(distanceBox!, southBox!)).toBe(false)
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
})
