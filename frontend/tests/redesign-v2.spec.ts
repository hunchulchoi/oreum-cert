import { expect, test, type Page } from '@playwright/test'

const OREUM = { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }

async function mockBase(page: Page, { signedIn = false } = {}) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => signedIn
    ? route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: false } })
    : route.fulfill({ status: 401 }))
  await page.route('**/api/v1/me/progress', route => route.fulfill({
    json: { approvedOreums: 0, totalOreums: 100, earnedBadges: [] },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums?*', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { oreum: OREUM, mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
}

async function grantLocation(page: Page) {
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
}

async function measureLocation(page: Page) {
  await page.getByRole('button', { name: 'GPS 위치 확인 시작' }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click({ timeout: 3000 }).catch(() => {})
}

test('bottom navigation exposes four live tabs: explore, certify, album, records', async ({ page }) => {
  await mockBase(page)
  await page.goto('/')

  const nav = page.getByRole('navigation', { name: '주요 메뉴' })
  await expect(nav.getByRole('button', { name: '탐색', exact: true })).toBeVisible()
  await expect(nav.getByRole('button', { name: '인증', exact: true })).toBeVisible()
  await expect(nav.getByRole('button', { name: '앨범', exact: true })).toBeVisible()
  await expect(nav.getByRole('button', { name: '내 기록', exact: true })).toBeVisible()
})

test('explore tab holds oreum search and moves to certification on CTA', async ({ page }) => {
  await mockBase(page, { signedIn: true })
  await page.goto('/#explore')

  await expect(page.locator('#oreum-search')).toBeVisible()
  await page.locator('#oreum-search').fill('검수')
  await page.getByRole('button', { name: '오름 검색' }).click()
  await page.getByRole('button', { name: /검수오름/ }).click()

  await page.getByRole('button', { name: '이 오름 인증하기' }).click()
  await expect(page).toHaveURL(/#certification$/)
  await expect(page.getByRole('button', { name: 'GPS 위치 확인 시작' })).toBeVisible()
})

test('certification advances one screen per step: location, photo, result', async ({ page }) => {
  await mockBase(page, { signedIn: true })
  await grantLocation(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', reasonCode: 'WITHIN_POLICY', distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1 },
  }))
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({
    json: { verificationId: 'verification-1', status: 'UPLOADED' },
  }))
  let verificationCalls = 0
  await page.route('**/api/v1/me/verifications', route => {
    verificationCalls += 1
    route.fulfill({ json: verificationCalls === 1 ? [] : [{
      verificationId: 'verification-1', oreumId: 'oreum-1', status: 'REVIEW_PENDING', reason: null,
      updatedAt: '2026-09-17T01:00:00Z',
      location: { verdict: 'QUALIFIED', reasonCode: 'WITHIN_POLICY', distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1, policyVersion: 1 },
      album: { photos: [{ photoId: 'photo-1', cover: true, contentType: 'image/jpeg' }] },
    }] })
  })
  await page.goto('/')

  // Step 1: location only
  await expect(page.getByRole('button', { name: 'GPS 위치 확인 시작' })).toBeVisible()
  await expect(page.locator('#photos')).toHaveCount(0)

  await measureLocation(page)

  // Step 2: photo only — map and GPS CTA leave the screen
  await expect(page.locator('#photos')).toBeVisible()
  await expect(page.getByRole('button', { name: 'GPS 위치 확인 시작' })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '인증 지점 다시 확인' })).toHaveCount(0)
})

test('out-of-range verdict shows km distance, hides photo CTA, keeps remeasure', async ({ page }) => {
  await mockBase(page, { signedIn: true })
  await grantLocation(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'OUT_OF_RANGE', reasonCode: 'OUT_OF_RANGE', distanceBucketMeters: 10953860, accuracyBucketMeters: 30, measuredAgeSeconds: 2 },
  }))
  await page.goto('/')
  await measureLocation(page)

  await expect(page.locator('.result-distance')).toContainText('약 10,953.9km')
  await expect(page.locator('.result-distance')).toContainText('반경 밖')
  await expect(page.getByText('10953860')).toHaveCount(0)
  await expect(page.locator('#photos')).toHaveCount(0)
  await expect(page.getByRole('button', { name: '인증 지점 다시 확인' })).toBeVisible()
  await expect(page.locator('.result-meta', { hasText: '정확도 ±30m' })).toBeVisible()
})

test('review-required verdict marks photo submission as manual-review only', async ({ page }) => {
  await mockBase(page, { signedIn: true })
  await grantLocation(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'REVIEW_REQUIRED', reasonCode: 'LOW_ACCURACY', distanceBucketMeters: 60, accuracyBucketMeters: 120, measuredAgeSeconds: 3 },
  }))
  await page.goto('/')
  await measureLocation(page)

  await expect(page.locator('.result-meta', { hasText: '정확도 ±120m' })).toBeVisible()
  await expect(page.locator('.review-banner')).toContainText('수동 검토')
  await expect(page.getByRole('button', { name: '수동 검토용 사진 제출' })).toBeVisible()
})

test('album tab shows signed-out CTA and member photo thumbnails', async ({ page }) => {
  await mockBase(page)
  await page.goto('/#album')
  await expect(page.locator('.album-view').getByRole('link', { name: /카카오/ })).toBeVisible()

  const signedIn = await page.context().newPage()
  await mockBase(signedIn, { signedIn: true })
  await signedIn.route('**/api/v1/me/verifications', route => route.fulfill({ json: [{
    verificationId: 'verification-1', oreumId: 'oreum-1', status: 'APPROVED', reason: null,
    updatedAt: '2026-09-16T01:00:00Z', location: null,
    album: { photos: [{ photoId: 'photo-1', cover: true, contentType: 'image/jpeg' }] },
  }] }))
  await signedIn.route('**/api/v1/verifications/verification-1/photos/photo-1/thumbnail-access-link', route => route.fulfill({
    json: { url: 'https://img.example/thumb-1.jpg' },
  }))
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64')
  await signedIn.route('https://img.example/**', route => route.fulfill({ status: 200, contentType: 'image/png', body: png }))
  await signedIn.goto('/#album')
  const thumb = signedIn.locator('.album-grid img').first()
  await expect(thumb).toBeVisible()
  await expect(thumb).toHaveAttribute('src', 'https://img.example/thumb-1.jpg')
  await signedIn.close()
})

test('records tab shows progress and badge shell even at zero', async ({ page }) => {
  await mockBase(page, { signedIn: true })
  await page.goto('/#record')

  await expect(page.locator('.record-progress progress')).toHaveAttribute('max', '100')
  await expect(page.locator('.record-progress progress')).toHaveAttribute('value', '0')
  await expect(page.getByText('달성 배지')).toBeVisible()
})

test('receipt hides the raw verification id behind a details toggle', async ({ page }) => {
  await mockBase(page, { signedIn: true })
  await grantLocation(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', reasonCode: 'WITHIN_POLICY', distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1 },
  }))
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({
    json: { verificationId: 'verification-1', status: 'UPLOADED' },
  }))
  await page.route('**/api/v1/verifications/verification-1/photos', route => route.fulfill({ status: 201, json: { uploadedCount: 1 } }))
  let verificationCalls = 0
  await page.route('**/api/v1/me/verifications', route => {
    verificationCalls += 1
    route.fulfill({ json: verificationCalls === 1 ? [] : [{
      verificationId: 'verification-1', oreumId: 'oreum-1', status: 'REVIEW_PENDING', reason: null,
      updatedAt: '2026-09-17T01:00:00Z',
      location: { verdict: 'QUALIFIED', reasonCode: 'WITHIN_POLICY', distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1, policyVersion: 1 },
      album: { photos: [{ photoId: 'photo-1', cover: true, contentType: 'image/jpeg' }] },
    }] })
  })
  await page.goto('/')
  await measureLocation(page)

  await page.locator('#photos').setInputFiles({ name: 'trail.jpg', mimeType: 'image/jpeg', buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]) })
  await page.getByRole('button', { name: '사진 제출' }).click()

  const receipt = page.locator('.receipt')
  await expect(receipt).toBeVisible()
  const idRow = page.getByTestId('receipt-id')
  await expect(idRow).toHaveText('verification-1')
  await expect(idRow).toBeHidden()
  await receipt.locator('summary').click()
  await expect(idRow).toBeVisible()
})

test('returning to the location stage keeps a CTA that resumes the photo step', async ({ page }) => {
  await mockBase(page, { signedIn: true })
  await grantLocation(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', reasonCode: 'WITHIN_POLICY', distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1 },
  }))
  await page.goto('/')
  await measureLocation(page)

  await page.locator('#photos').setInputFiles({ name: 'trail.jpg', mimeType: 'image/jpeg', buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]) })
  await page.getByRole('button', { name: '‹ 위치 확인' }).click()

  const resume = page.getByRole('button', { name: '현장 사진 선택하기' })
  await expect(resume).toBeVisible()
  await resume.click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeVisible()
  await expect(page.locator('.photo-previews .photo-preview')).toHaveCount(1)
})

test('album reflects a photo submitted after the records cache was filled', async ({ page }) => {
  const earlier = {
    verificationId: 'verification-0', oreumId: 'oreum-2', status: 'APPROVED', reason: null,
    updatedAt: '2026-09-15T01:00:00Z', location: null,
    album: { photos: [{ photoId: 'photo-0', cover: true, contentType: 'image/jpeg' }] },
  }
  const submitted = {
    verificationId: 'verification-1', oreumId: 'oreum-1', status: 'REVIEW_PENDING', reason: null,
    updatedAt: '2026-09-17T01:00:00Z',
    location: { verdict: 'QUALIFIED', reasonCode: 'WITHIN_POLICY', distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1, policyVersion: 1 },
    album: { photos: [{ photoId: 'photo-1', cover: true, contentType: 'image/jpeg' }] },
  }
  await mockBase(page, { signedIn: true })
  await grantLocation(page)
  let submissions = 0
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: submissions > 0 ? [submitted, earlier] : [earlier] }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', reasonCode: 'WITHIN_POLICY', distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1 },
  }))
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    submissions += 1
    return route.fulfill({ json: { verificationId: 'verification-1', status: 'UPLOADED' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => route.fulfill({ status: 201, json: { uploadedCount: 1 } }))
  await page.route('**/api/v1/verifications/*/photos/*/thumbnail-access-link', route => route.fulfill({
    json: { url: `https://img.example/${route.request().url().split('/photos/')[1]}` },
  }))
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64')
  await page.route('https://img.example/**', route => route.fulfill({ status: 200, contentType: 'image/png', body: png }))

  await page.goto('/')
  await measureLocation(page)
  await page.locator('#photos').setInputFiles({ name: 'trail.jpg', mimeType: 'image/jpeg', buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]) })
  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.locator('.receipt')).toBeVisible()

  await page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '앨범', exact: true }).click()
  await expect(page.locator('.album-grid li')).toHaveCount(2)
})

test('kakao login button keeps the Kakao brand color, not the moss CTA color', async ({ page }) => {
  await mockBase(page)
  await page.goto('/')
  const kakao = page.getByRole('link', { name: /카카오/ }).first()
  await expect(kakao).toBeVisible()
  const color = await kakao.evaluate(el => getComputedStyle(el).backgroundColor)
  expect(color).toBe('rgb(254, 229, 0)')
})
