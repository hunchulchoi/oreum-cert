import { expect, test, type Page } from '@playwright/test'

async function reachPhotoStep(page: Page) {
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
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.locator('#photos')).toBeVisible()
  await page.locator('#photos').setInputFiles({
    name: 'cover.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('fake-jpeg'),
  })
}

test('a successful submission completes and cannot create another verification', async ({ page }) => {
  let creations = 0
  let uploads = 0
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    creations += 1
    return route.fulfill({ json: { verificationId: 'verification-1' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => {
    uploads += 1
    return route.fulfill({ json: { uploaded: 1 } })
  })
  await reachPhotoStep(page)

  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.getByTestId('receipt-id')).toHaveText('verification-1')
  await expect(page.getByTestId('review-status')).toHaveText('상태를 불러오지 못함')
  await expect(page.locator('#photos')).toBeHidden()

  expect(creations).toBe(1)
  expect(uploads).toBe(1)
})

test('an upload failure retries against the same verification instead of creating a new one', async ({ page }) => {
  let creations = 0
  let uploads = 0
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    creations += 1
    return route.fulfill({ json: { verificationId: 'verification-1' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => {
    uploads += 1
    return route.fulfill(uploads === 1 ? { status: 500 } : { json: { uploaded: 1 } })
  })
  await reachPhotoStep(page)

  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.getByText('사진을 제출하지 못했습니다. 같은 사진으로 다시 시도해 주세요.')).toBeVisible()

  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.getByTestId('receipt-id')).toHaveText('verification-1')
  await expect(page.getByTestId('review-status')).toHaveText('상태를 불러오지 못함')

  expect(creations).toBe(1)
  expect(uploads).toBe(2)
})

test('rapid repeated clicks issue a single creation request', async ({ page }) => {
  let creations = 0
  let uploads = 0
  await page.route('**/api/v1/oreums/oreum-1/verifications', async route => {
    creations += 1
    await new Promise(resolve => setTimeout(resolve, 150))
    return route.fulfill({ json: { verificationId: 'verification-1' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => {
    uploads += 1
    return route.fulfill({ json: { uploaded: 1 } })
  })
  await reachPhotoStep(page)

  const submit = page.getByRole('button', { name: '사진 제출' })
  await submit.evaluate(button => {
    button.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    button.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  })
  await expect(page.getByTestId('receipt-id')).toHaveText('verification-1')
  await expect(page.getByTestId('review-status')).toHaveText('상태를 불러오지 못함')

  expect(creations).toBe(1)
  expect(uploads).toBe(1)
})
