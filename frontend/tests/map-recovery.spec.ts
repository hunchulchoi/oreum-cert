import { expect, test, type Page } from '@playwright/test'

const OREUM = { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }
const DETAIL = { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } }
const KAKAO_STUB = `window.kakao={maps:{load:function(callback){callback()},LatLng:function(){},Map:function(element){element.dataset.mapReady='true'},Marker:function(){this.setMap=function(){}},Circle:function(){this.setMap=function(){}}}}`

async function mockBase(page: Page) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: true, javascriptKey: 'test-js-key' } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
}

test('offers an in-page retry after the Kakao SDK fails and succeeds without a reload', async ({ page }) => {
  await mockBase(page)
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: DETAIL }))
  let sdkRequests = 0
  await page.route('https://dapi.kakao.com/**', route => {
    sdkRequests += 1
    return sdkRequests === 1 ? route.abort() : route.fulfill({ contentType: 'application/javascript', body: KAKAO_STUB })
  })

  await page.goto('/')

  const status = page.getByRole('status').filter({ hasText: '지도를 불러오지 못했습니다' })
  await expect(status).toBeVisible()
  await expect(page.getByText('데모 설정 · 검수 정상 · 인증 반경 100m')).toBeVisible()

  const retry = page.getByRole('button', { name: '지도 다시 불러오기' })
  await expect(retry).toBeVisible()
  await retry.click()

  await expect(page.getByRole('img', { name: '검수오름 가상 인증 지점 지도' })).toHaveAttribute('data-map-ready', 'true')
  await expect(status).toBeHidden()
  expect(sdkRequests).toBe(2)
})

test('recovers the verification point info when its API fails once', async ({ page }) => {
  await mockBase(page)
  let detailRequests = 0
  await page.route('**/api/v1/oreums/oreum-1', route => {
    detailRequests += 1
    return detailRequests === 1 ? route.fulfill({ status: 503 }) : route.fulfill({ json: DETAIL })
  })
  await page.route('https://dapi.kakao.com/**', route => route.fulfill({
    contentType: 'application/javascript', body: KAKAO_STUB,
  }))

  await page.goto('/')

  const status = page.getByRole('status').filter({ hasText: '인증 지점 정보를 불러오지 못했습니다' })
  await expect(status).toBeVisible()

  await page.getByRole('button', { name: '지도 다시 불러오기' }).click()

  await expect(page.getByRole('img', { name: '검수오름 가상 인증 지점 지도' })).toHaveAttribute('data-map-ready', 'true')
  await expect(page.getByText('데모 설정 · 검수 정상 · 인증 반경 100m')).toBeVisible()
  expect(detailRequests).toBe(2)
})

test('keeps retrying responsive across repeated SDK failures and prunes dead script tags', async ({ page }) => {
  await mockBase(page)
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: DETAIL }))
  let sdkRequests = 0
  await page.route('https://dapi.kakao.com/**', route => {
    sdkRequests += 1
    return sdkRequests < 3 ? route.abort() : route.fulfill({ contentType: 'application/javascript', body: KAKAO_STUB })
  })

  await page.goto('/')
  const retry = page.getByRole('button', { name: '지도 다시 불러오기' })
  await expect(retry).toBeVisible()
  await retry.click()
  await expect(page.getByRole('status').filter({ hasText: '지도를 불러오지 못했습니다' })).toBeVisible()
  await retry.click()
  await expect(page.getByRole('img', { name: '검수오름 가상 인증 지점 지도' })).toHaveAttribute('data-map-ready', 'true')
  expect(sdkRequests).toBe(3)
  expect(await page.locator('head script[src*="dapi.kakao.com"]').count()).toBe(1)
})

test('surfaces a retryable failure when the Kakao SDK loads but never initializes', async ({ page }) => {
  await mockBase(page)
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: DETAIL }))
  await page.route('https://dapi.kakao.com/**', route => route.fulfill({
    contentType: 'application/javascript', body: 'window.kakao={maps:{load:function(){}}}',
  }))

  await page.goto('/')
  await expect(page.getByRole('status').filter({ hasText: '지도를 불러오지 못했습니다' })).toBeVisible({ timeout: 15000 })
  await expect(page.getByRole('button', { name: '지도 다시 불러오기' })).toBeVisible()
})

test('ignores duplicate retry activations and keeps focus while reloading', async ({ page }) => {
  await mockBase(page)
  let detailRequests = 0
  await page.route('**/api/v1/oreums/oreum-1', async route => {
    detailRequests += 1
    if (detailRequests === 1) return route.fulfill({ status: 503 })
    await new Promise(resolve => setTimeout(resolve, 400))
    return route.fulfill({ json: DETAIL })
  })
  await page.route('https://dapi.kakao.com/**', route => route.fulfill({
    contentType: 'application/javascript', body: KAKAO_STUB,
  }))

  await page.goto('/')
  const retry = page.getByRole('button', { name: '지도 다시 불러오기' })
  await expect(retry).toBeVisible()
  await retry.click()
  await expect(page.getByRole('status').filter({ hasText: '지도를 불러오는 중' })).toBeVisible()
  await expect(page.locator(':focus')).toHaveClass(/map-retry/)
  await page.locator('button.map-retry').dispatchEvent('click')

  await expect(page.getByRole('img', { name: '검수오름 가상 인증 지점 지도' })).toHaveAttribute('data-map-ready', 'true')
  expect(detailRequests).toBe(2)
})

test('reinitializes the map when returning to the location stage', async ({ page }) => {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: true, javascriptKey: 'test-js-key' } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true } }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: DETAIL }))
  await page.route('https://dapi.kakao.com/**', route => route.fulfill({
    contentType: 'application/javascript',
    body: `window.kakao={maps:{load:function(callback){callback()},LatLng:function(){},LatLngBounds:function(){this.extend=function(){}},Map:function(element){window.__mapInit=(window.__mapInit||0)+1;element.dataset.mapReady='true';element.appendChild(document.createElement('i'));this.setCenter=function(){};this.setBounds=function(){}},Marker:function(){this.setMap=function(){}},Circle:function(){this.setMap=function(){}},CustomOverlay:function(){this.setMap=function(){}}}}`,
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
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

  await page.goto('/')
  await expect(page.getByRole('img', { name: '검수오름 가상 인증 지점 지도' })).toHaveAttribute('data-map-ready', 'true')

  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await page.getByRole('button', { name: '‹ 위치 확인' }).click()

  await expect(page.locator('.kakao-map')).toHaveAttribute('data-map-ready', 'true')
  expect(await page.evaluate(() => (window as unknown as { __mapInit?: number }).__mapInit ?? 0)).toBe(2)
})

test('a map failure does not block the GPS certification flow', async ({ page }) => {
  await mockBase(page)
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: DETAIL }))
  await page.route('https://dapi.kakao.com/**', route => route.abort())
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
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

  await page.goto('/')
  await expect(page.getByRole('status').filter({ hasText: '지도를 불러오지 못했습니다' })).toBeVisible()

  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByText('데모 판정 기준을 충족했습니다.')).toBeVisible()
})
