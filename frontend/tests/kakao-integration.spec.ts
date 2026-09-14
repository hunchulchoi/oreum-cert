import { expect, test } from '@playwright/test'

test.use({ viewport: { width: 360, height: 800 } })

test('offers Kakao login and renders the selected oreum on Kakao Maps without overflowing mobile', async ({ page }) => {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: true, maps: { enabled: true, javascriptKey: 'test-js-key' } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
  }))
  await page.route('https://dapi.kakao.com/**', route => route.fulfill({
    contentType: 'application/javascript',
    body: `window.kakao={maps:{load:function(callback){callback()},LatLng:function(){},Map:function(element){element.dataset.mapReady='true'},Marker:function(){this.setMap=function(){}},Circle:function(){this.setMap=function(){}}}}`,
  }))

  await page.goto('/')

  const login = page.getByRole('link', { name: '카카오로 시작하기' })
  await expect(login).toHaveAttribute('href', '/api/v1/auth/kakao')
  const map = page.getByRole('img', { name: '검수오름 가상 인증 지점 지도' })
  await expect(map).toHaveAttribute('data-map-ready', 'true')
  await expect(page.getByText('데모 설정 · 검수 정상 · 인증 반경 100m')).toBeVisible()
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
})

test('keeps the certification flow usable when the Kakao Maps SDK cannot load', async ({ page }) => {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: true, javascriptKey: 'test-js-key' } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
  }))
  await page.route('https://dapi.kakao.com/**', route => route.abort())

  await page.goto('/')

  await expect(page.getByText('지도를 불러오지 못했습니다. 데모 판정은 GPS로 계속 진행할 수 있어요.')).toBeVisible()
  await expect(page.getByRole('button', { name: /GPS 위치 확인 시작/ })).toBeEnabled()
})
