import { expect, test, type Page } from '@playwright/test'

async function mockOreum(page: Page, radiusMeters = 100) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: true, javascriptKey: 'test-js-key' } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters } },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
}

async function mockKakaoSdk(page: Page) {
  await page.route('https://dapi.kakao.com/**', route => route.fulfill({
    contentType: 'application/javascript',
    body: `window.kakao={maps:{load:function(callback){callback()},LatLng:function(){},Map:function(element){element.dataset.mapReady='true'},Marker:function(){this.setMap=function(){}},Circle:function(){this.setMap=function(){}}}}`,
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

async function requestLocationPermission(page: Page) {
  await page.getByRole('button', { name: 'GPS 위치 확인 시작' }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
}

test('initial load shows an unmeasured state without distance or completion claims', async ({ page }) => {
  await mockOreum(page)
  await page.goto('/')

  await expect(page.locator('.dial .target b')).toHaveText('—')
  await expect(page.locator('.result strong')).toContainText('—')
  await expect(page.locator('.result b').first()).toContainText('데모 위치 판정을 시작해 주세요')
  await expect(page.locator('.steps article').first().locator('em')).toHaveText('진행 전')
  await expect(page.getByText('68m')).toBeHidden()
  await expect(page.getByText('확인 완료')).toBeHidden()
  await expect(page.getByRole('button', { name: 'GPS 위치 확인 시작' })).toBeEnabled()
})

test('a failed location attempt keeps the unmeasured state', async ({ page }) => {
  await mockOreum(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    status: 422,
    json: { code: 'LOCATION_DECISION_REJECTED' },
  }))
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.getByText('데모 위치 판정을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.', { exact: true })).toBeVisible()
  await expect(page.locator('.dial .target b')).toHaveText('—')
  await expect(page.locator('.result strong')).toContainText('—')
  await expect(page.locator('.steps article').first().locator('em')).toHaveText('진행 전')
  await expect(page.getByRole('button', { name: 'GPS 위치 확인 시작' })).toBeEnabled()
  await expect(page.locator('#photos')).toBeHidden()
})

test('a qualified decision shows the measured distance bucket, not zero', async ({ page }) => {
  await mockOreum(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.locator('.dial .target b')).toHaveText('20m')
  await expect(page.locator('.result strong')).toContainText('완료')
  await expect(page.locator('.steps article').first().locator('em')).toHaveText('확인 완료')
  await expect(page.getByRole('button', { name: '현장 사진 선택하기' })).toBeEnabled()
})

test('a review-required decision shows review state and leads to photo submission', async ({ page }) => {
  await mockOreum(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'REVIEW_REQUIRED', distanceBucketMeters: 100 },
  }))
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.getByText('데모 자동 판정 대신 검토가 필요합니다. 현장 사진을 첨부해 주세요.')).toBeVisible()
  await expect(page.locator('.dial .target b')).toHaveText('100m')
  await expect(page.locator('.result strong')).toContainText('검토 필요')
  await expect(page.locator('.steps article').first().locator('em')).toHaveText('검토 필요')
  const cta = page.getByRole('button', { name: '현장 사진 선택하기' })
  await expect(cta).toBeEnabled()
  await expect(page.locator('#photos')).toBeVisible()
  await expect(page.getByText('위치 인증 완료')).toBeHidden()

  await cta.click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()
})

test('the dial radius follows the API even when Kakao Maps is disabled', async ({ page }) => {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 250 } },
  }))
  await page.goto('/')

  const dial = page.locator('.dial')
  await expect(dial).toHaveAttribute('aria-label', 'GPS 인증 반경 250m')
  await expect(dial.locator('.radius')).toContainText('250m')
})

test('the dial radius follows the verification point radius from the API', async ({ page }) => {
  await mockOreum(page, 250)
  await mockKakaoSdk(page)
  await page.goto('/')

  const dial = page.locator('.dial')
  await expect(dial).toHaveAttribute('aria-label', 'GPS 인증 반경 250m')
  await expect(dial.locator('.radius')).toContainText('250m')
})
