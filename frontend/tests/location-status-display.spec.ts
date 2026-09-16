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
    body: `window.kakao={maps:{load:function(callback){callback()},LatLng:function(lat,lng){this.lat=lat;this.lng=lng},LatLngBounds:function(){this.points=[];this.extend=function(p){this.points.push(p)}},Map:function(element){element.dataset.mapReady='true';this.setBounds=function(b){window.__mapBounds=b};this.setCenter=function(){}},Marker:function(o){window.__markers=(window.__markers||[]).concat([o]);this.setMap=function(){}},Circle:function(o){window.__circles=(window.__circles||[]).concat([o]);this.setMap=function(m){if(m===null){window.__overlayDetach=(window.__overlayDetach||0)+1}}},CustomOverlay:function(o){window.__overlays=(window.__overlays||[]).concat([o]);this.setMap=function(m){if(m===null){window.__overlayDetach=(window.__overlayDetach||0)+1}}}}}`,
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

  await expect(page.locator('.result-distance')).toHaveCount(0)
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
  await expect(page.locator('.result-distance')).toHaveCount(0)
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

  await expect(page.locator('.result-distance')).toHaveText('인증 지점과 약 20m')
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
  await expect(page.locator('.result-distance')).toHaveText('인증 지점과 약 100m')
  await expect(page.locator('.result strong')).toContainText('검토 필요')
  await expect(page.locator('.steps article').first().locator('em')).toHaveText('검토 필요')
  const cta = page.getByRole('button', { name: '현장 사진 선택하기' })
  await expect(cta).toBeEnabled()
  await expect(page.locator('#photos')).toBeVisible()
  await expect(page.getByText('위치 인증 완료')).toBeHidden()

  await cta.click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()
})

test('the verification radius follows the API even when Kakao Maps is disabled', async ({ page }) => {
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

  await expect(page.locator('.oreum-record dd', { hasText: '인증 반경 250m' })).toBeVisible()
})

test('the map circle follows the verification point radius from the API', async ({ page }) => {
  await mockOreum(page, 250)
  await mockKakaoSdk(page)
  await page.goto('/')

  await expect(page.getByText('데모 설정 · 검수 정상 · 인증 반경 250m')).toBeVisible()
  await expect.poll(() => page.evaluate(() =>
    ((window as unknown as { __circles?: { radius: number }[] }).__circles ?? []).map(circle => circle.radius)
  )).toContain(250)
})

test('plots the measured position and fits the map to both points', async ({ page }) => {
  await mockOreum(page)
  await mockKakaoSdk(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)

  await expect.poll(() => page.evaluate(() =>
    ((window as unknown as { __overlays?: { content: string }[] }).__overlays ?? []).length
  )).toBe(1)
  await expect.poll(() => page.evaluate(() =>
    ((window as unknown as { __circles?: { radius: number }[] }).__circles ?? []).length
  )).toBe(2)
  await expect.poll(() => page.evaluate(() =>
    ((window as unknown as { __mapBounds?: { points: unknown[] } }).__mapBounds?.points ?? []).length
  )).toBe(2)
})

test('detaches stale measured-position overlays when retrying after out-of-range', async ({ page }) => {
  await mockOreum(page)
  await mockKakaoSdk(page)
  let call = 0
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: call++ === 0
      ? { verdict: 'OUT_OF_RANGE', distanceBucketMeters: 500 }
      : { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)
  await expect(page.locator('.result-distance')).toHaveText('인증 지점과 약 500m')

  await page.getByRole('button', { name: '인증 지점 다시 확인' }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.locator('.result-distance')).toHaveText('인증 지점과 약 20m')

  await expect.poll(() => page.evaluate(() =>
    (window as unknown as { __overlayDetach?: number }).__overlayDetach ?? 0
  )).toBe(2)
  await expect.poll(() => page.evaluate(() =>
    ((window as unknown as { __overlays?: unknown[] }).__overlays ?? []).length
  )).toBe(2)
})

test('clears the stale distance and overlays while retrying after out-of-range', async ({ page }) => {
  await mockOreum(page)
  await mockKakaoSdk(page)
  let call = 0
  let release!: () => void
  const pending = new Promise<void>(resolve => { release = resolve })
  await page.route('**/api/v1/location-decisions', route => {
    if (call++ === 0) return route.fulfill({ json: { verdict: 'OUT_OF_RANGE', distanceBucketMeters: 500 } })
    return pending.then(() => route.fulfill({ json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 } }))
  })
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)
  await expect(page.locator('.result-distance')).toHaveText('인증 지점과 약 500m')

  await page.getByRole('button', { name: '인증 지점 다시 확인' }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()

  await expect(page.locator('.result-distance')).toHaveCount(0)
  await expect.poll(() => page.evaluate(() =>
    (window as unknown as { __overlayDetach?: number }).__overlayDetach ?? 0
  )).toBe(2)

  release()
  await expect(page.locator('.result-distance')).toHaveText('인증 지점과 약 20m')
})

test('asks for confirmation before switching oreum after an out-of-range verdict', async ({ page }) => {
  await mockOreum(page)
  await page.route('**/api/v1/oreums?size=20*', route => route.fulfill({
    json: { items: [
      { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' },
      { id: 'oreum-2', name: '다른오름', region: '제주', difficulty: '보통', synthetic: true, altitudeMeters: 200, summary: '다른 검수 오름' },
    ] },
  }))
  await page.route('**/api/v1/oreums/oreum-2', route => route.fulfill({
    json: { mapLocation: { latitude: 33.6, longitude: 126.6, label: '다른 정상', radiusMeters: 150 } },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'OUT_OF_RANGE', distanceBucketMeters: 500 },
  }))
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)
  await expect(page.locator('.result-distance')).toHaveText('인증 지점과 약 500m')

  await page.getByRole('button', { name: '검색' }).click()
  await page.getByRole('button', { name: /다른오름/ }).click()

  await expect(page.getByRole('dialog')).toBeVisible()
  await page.getByRole('button', { name: '오름 변경하고 초기화' }).click()
  await expect(page.locator('.result-distance')).toHaveCount(0)
})

test('announces the distance to screen readers when out of range', async ({ page }) => {
  await mockOreum(page)
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'OUT_OF_RANGE', distanceBucketMeters: 500 },
  }))
  await grantLocation(page)
  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.locator('.result [role="status"]')).toContainText('거리 약 500미터')
})
