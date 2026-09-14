import { expect, test, type Page, type Route } from '@playwright/test'

const OREUM = {
  id: 'oreum-1',
  name: '검수오름',
  region: '제주',
  difficulty: '쉬움',
  synthetic: true, altitudeMeters: 123,
  summary: '검수용 오름',
}

async function mockBase(page: Page, oauthEnabled = false) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
  }))
}

async function mockLocation(page: Page, verdict: 'QUALIFIED' | 'REVIEW_REQUIRED') {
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
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict, distanceBucketMeters: verdict === 'QUALIFIED' ? 20 : 100 },
  }))
}

async function completeLocation(page: Page) {
  await page.getByRole('button', { name: 'GPS 위치 확인 시작' }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
}

test('the logged-out primary action names the Kakao login behavior', async ({ page }) => {
  await mockBase(page, true)
  await page.goto('/')

  const login = page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })
  await expect(login).toHaveAttribute('href', '/api/v1/auth/kakao')
  await expect(page.getByRole('button', { name: /GPS 위치 확인/ })).toHaveCount(0)
})

test('does not expose an anonymous action until profile and integration settings resolve', async ({ page }) => {
  let finishProfile!: () => Promise<void>
  let finishIntegrations!: () => Promise<void>
  await page.route('**/api/v1/me/profile', route => new Promise<void>(resolve => {
    finishProfile = async () => { await route.fulfill({ status: 401 }); resolve() }
  }))
  await page.route('**/api/v1/public/integrations', route => new Promise<void>(resolve => {
    finishIntegrations = async () => { await route.fulfill({
      json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } },
    }); resolve() }
  }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.goto('/')

  await expect(page.getByRole('heading', { name: '검수오름' })).toBeVisible()
  await expect(page.locator('.primary-action')).toHaveCount(0)
  await expect(page.getByText('MVP DEMO')).toHaveCount(0)
  await finishProfile()
  await expect(page.locator('.primary-action')).toHaveCount(0)
  await finishIntegrations()
  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
})

test('allows a confirmed member to start GPS while integration settings are pending', async ({ page }) => {
  await page.route('**/api/v1/me/profile', route => route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원' } }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  let finishIntegrations!: () => Promise<void>
  await page.route('**/api/v1/public/integrations', route => new Promise<void>(resolve => {
    finishIntegrations = async () => { await route.fulfill({ status: 503 }); resolve() }
  }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.goto('/')

  await expect(page.getByRole('button', { name: 'GPS 위치 확인 시작' })).toBeEnabled()
  await finishIntegrations()
})

test('does not mistake failed integration settings for anonymous demo mode', async ({ page }) => {
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ status: 503 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.goto('/')

  await expect(page.getByRole('heading', { name: '검수오름' })).toBeVisible()
  await expect(page.locator('.primary-action')).toHaveCount(0)
  await expect(page.getByText('MVP DEMO')).toHaveCount(0)
})

test('the ready stage exposes one accurately named GPS trigger', async ({ page }) => {
  await mockBase(page)
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'permissions', {
      configurable: true,
      value: { query: async () => ({ state: 'prompt' }) },
    })
  })
  await page.goto('/')

  const action = page.getByRole('button', { name: 'GPS 위치 확인 시작' })
  await expect(action).toHaveCount(1)
  await expect(page.getByRole('button', { name: /내 위치/ })).toHaveCount(0)
  await action.click()
  await expect(page.getByRole('heading', { name: '데모 위치 판정 전에 확인해 주세요' })).toBeVisible()
})

test('the GPS action reports measurement progress and deduplicates activation', async ({ page }) => {
  await mockBase(page)
  await page.addInitScript(() => {
    let locate: PositionCallback | undefined
    Object.defineProperty(navigator, 'permissions', { configurable: true, value: { query: async () => ({ state: 'granted' }) } })
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (success: PositionCallback) => { locate = success } },
    })
    Object.assign(window, {
      __locationReady: () => Boolean(locate),
      __finishLocation: () => locate?.({
        coords: { latitude: 33.52, longitude: 126.83, accuracy: 10 }, timestamp: Date.now(),
      } as GeolocationPosition),
    })
  })
  let challenges = 0
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => {
    challenges += 1
    return route.fulfill({ json: { id: 'challenge-1', nonce: 'nonce-1' } })
  })
  await page.route('**/api/v1/location-decisions', route => route.fulfill({ json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 } }))
  await page.goto('/')

  const action = page.getByRole('button', { name: 'GPS 위치 확인 시작' })
  await action.dblclick({ force: true })
  const progress = page.getByRole('button', { name: 'GPS 위치 측정 중…' })
  await expect(progress).toBeDisabled()
  await expect(progress).toHaveAttribute('aria-busy', 'true')
  expect(challenges).toBe(1)
  await expect.poll(() => page.evaluate(() => (window as Window & { __locationReady: () => boolean }).__locationReady())).toBe(true)
  await page.evaluate(() => (window as Window & { __finishLocation: () => void }).__finishLocation())
  await expect(page.getByRole('button', { name: '현장 사진 선택하기' })).toBeEnabled()
})

for (const verdict of ['QUALIFIED', 'REVIEW_REQUIRED'] as const) {
  test(`${verdict} leads to photo selection without presenting the review state as complete`, async ({ page }) => {
    await mockBase(page)
    await mockLocation(page, verdict)
    await page.goto('/')
    await completeLocation(page)

    const action = page.getByRole('button', { name: '현장 사진 선택하기' })
    await expect(action).toBeEnabled()
    await expect(page.locator('.result strong')).toContainText(verdict === 'QUALIFIED' ? '완료' : '검토 필요')
    if (verdict === 'REVIEW_REQUIRED') await expect(page.getByText('위치 인증 완료')).toHaveCount(0)

    await page.locator('body').focus()
    await action.click()
    await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()

    await page.locator('#photos').setInputFiles({
      name: 'proof.jpg',
      mimeType: 'image/jpeg',
      buffer: Buffer.from('photo'),
    })
    await expect(action).toHaveCount(0)
    await expect(page.getByRole('button', { name: '사진 제출', exact: true })).toBeEnabled()
  })
}

test('successful photo submission exposes an explicit record action that opens the record', async ({ page }) => {
  await mockBase(page)
  await page.unroute('**/api/v1/me/profile')
  await page.route('**/api/v1/me/profile', route => route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원' } }))
  await mockLocation(page, 'QUALIFIED')
  let created = false
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    created = true
    return route.fulfill({ json: { verificationId: 'verification-1', status: 'UPLOADED' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => route.fulfill({ status: 201, json: { uploadedCount: 1 } }))
  await page.unroute('**/api/v1/me/verifications')
  await page.route('**/api/v1/me/verifications', async (route: Route) => route.fulfill({ json: created ? [{
      verificationId: 'verification-1', oreumId: 'oreum-1', status: 'REVIEW_PENDING', reason: null,
      updatedAt: '2026-09-14T08:00:00Z',
      location: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
      album: { photos: [{ photoId: 'photo-1', cover: true, contentType: 'image/jpeg' }] },
    }] : [] }))
  await page.goto('/')
  await completeLocation(page)
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출', exact: true }).click()

  await expect(page.locator('.primary-action')).toHaveCount(0)
  await expect(page.getByRole('heading', { name: '인증 접수' })).toBeFocused()
  const record = page.getByRole('button', { name: '인증 기록 보기' })
  await expect(record).toBeVisible()
  await record.click()
  await expect(page.getByRole('dialog', { name: '내 인증 기록' })).toBeVisible()
})
