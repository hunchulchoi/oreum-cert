import { expect, test, type Page } from '@playwright/test'

async function requestLocationPermission(page: Page) {
  await page.getByRole('button', { name: /인증 지점 확인/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
}

test('shows a recoverable modal when the browser denies location permission', async ({ page }) => {
  await page.addInitScript(() => {
    let requests = 0
    Object.defineProperty(window, '__locationRequests', { configurable: true, get: () => requests })
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (_success: PositionCallback, failure: PositionErrorCallback) => {
          requests += 1
          failure({ code: 1 } as GeolocationPositionError)
        },
      },
    })
  })

  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: {
      items: [{
        id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움',
        altitudeMeters: 123, summary: '검수용 오름',
      }],
    },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /인증 지점 확인/ }).click()

  const preflight = page.getByRole('dialog', { name: '위치 인증 전에 확인해 주세요' })
  await expect(preflight).toBeVisible()
  await expect(preflight.getByText('위치 권한을 차단하면 이 기기에서는 인증을 진행할 수 없어요.')).toBeVisible()
  await expect(preflight.getByText('차단한 뒤에도 브라우저 설정에서 위치를 다시 허용하면 인증할 수 있어요.')).toBeVisible()
  expect(await page.evaluate(() => (window as Window & { __locationRequests: number }).__locationRequests)).toBe(0)
  await expect(page.getByRole('button', { name: '위치 권한 요청하기' })).toBeFocused()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()

  const dialog = page.getByRole('dialog', { name: '위치 권한이 필요해요' })
  await expect(dialog).toBeVisible()
  await expect(dialog.getByText('휴대폰 브라우저에서 위치 권한을 허용해 주세요.')).toBeVisible()
  await expect(dialog.getByText('한 번 차단한 권한은 이 화면에서 바로 다시 물어볼 수 없어요.')).toBeVisible()
  await expect(dialog.getByRole('list', { name: '모바일 위치 권한 허용 방법' })).toContainText('oreum.devfor.link의 위치를 허용으로 바꿉니다.')
  await expect(page.getByRole('button', { name: '설정 후 다시 시도하기' })).toBeVisible()
  await expect(page.locator(':focus')).toHaveAttribute('aria-label', '안내 닫기')

  await page.keyboard.press('Escape')
  await expect(dialog).toBeHidden()
  await expect(page.getByRole('button', { name: /인증 지점 확인/ })).toBeFocused()
})

test('does not unlock photo submission when the location decision API fails', async ({ page }) => {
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
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    status: 422,
    json: { code: 'LOCATION_DECISION_REJECTED' },
  }))

  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.getByText('위치 인증 판정을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.')).toBeVisible()
  await expect(page.locator('#photos')).toBeHidden()
})

test('explains a location challenge API failure without showing a permission modal', async ({ page }) => {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    status: 503,
    json: { code: 'LOCATION_CHALLENGE_UNAVAILABLE' },
  }))

  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.getByText('위치 인증을 시작하지 못했습니다. 잠시 후 다시 시도해 주세요.')).toBeVisible()
  await expect(page.getByRole('dialog')).toBeHidden()
  await expect(page.locator('#photos')).toBeHidden()
})

test('explains a geolocation timeout without showing a permission modal', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (_success: PositionCallback, failure: PositionErrorCallback) => failure({ code: 3 } as GeolocationPositionError),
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
  await requestLocationPermission(page)

  await expect(page.getByText('위치 측정 시간이 초과되었습니다. 신호가 좋은 곳에서 다시 시도해 주세요.')).toBeVisible()
  await expect(page.getByRole('dialog')).toBeHidden()
  await expect(page.locator('#photos')).toBeHidden()
})

test('keeps photo submission locked when the server says the location is out of range', async ({ page }) => {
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
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'OUT_OF_RANGE', distanceMeters: 412 },
  }))

  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.getByText('인증 범위를 벗어났습니다. 인증 지점에 가까워진 뒤 다시 시도해 주세요.')).toBeVisible()
  await expect(page.locator('#photos')).toBeHidden()
})

test('unlocks photo submission when the server requires manual location review', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => success({
          coords: { latitude: 33.52, longitude: 126.83, accuracy: 60 },
          timestamp: Date.now(),
        } as GeolocationPosition),
      },
    })
  })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'REVIEW_REQUIRED', distanceMeters: 100 },
  }))

  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.getByText('자동 인증 대신 검토가 필요합니다. 현장 사진을 첨부해 주세요.')).toBeVisible()
  await expect(page.locator('#photos')).toBeVisible()
})

test('unlocks photo submission after a qualified location decision', async ({ page }) => {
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
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))

  await page.goto('/')
  await requestLocationPermission(page)

  await expect(page.getByText('인증 기준을 충족했습니다 · 거리 약 20m')).toBeVisible()
  await expect(page.locator('#photos')).toBeVisible()
  await expect(page.getByRole('button', { name: '위치 인증 완료' })).toBeDisabled()
})

test('allows a fresh location challenge retry after a decision response failure', async ({ page }) => {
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
  let challengeNumber = 0
  let decisionNumber = 0
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: `challenge-${++challengeNumber}`, nonce: `nonce-${challengeNumber}` },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill(decisionNumber++ === 0
    ? { status: 503, json: { code: 'RESPONSE_LOST' } }
    : { json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 } }))

  await page.goto('/')
  const action = page.getByRole('button', { name: /인증 지점 확인/ })
  await action.click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByText('위치 인증 판정을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.')).toBeVisible()
  await expect(action).toBeEnabled()

  await action.click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByText('인증 기준을 충족했습니다 · 거리 약 20m')).toBeVisible()
  await expect(page.locator('#photos')).toBeVisible()
  expect(challengeNumber).toBe(2)
})

test('explains when a suspended member cannot submit photos after location approval', async ({ page }) => {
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
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({
    status: 403,
    json: { code: 'MEMBER_SUSPENDED' },
  }))
  let photoUploadRequested = false
  await page.route('**/api/v1/verifications/*/photos', route => {
    photoUploadRequested = true
    return route.fulfill({ status: 201, json: { uploadedCount: 1 } })
  })

  await page.goto('/')
  await requestLocationPermission(page)
  await page.locator('#photos').setInputFiles({
    name: 'proof.jpg',
    mimeType: 'image/jpeg',
    buffer: Buffer.from('photo'),
  })
  await page.getByRole('button', { name: '사진 제출하기' }).click()

  await expect(page.getByText('현재 계정은 인증과 사진 제출을 할 수 없습니다. 계정 상태를 확인해 주세요.')).toBeVisible()
  expect(photoUploadRequested).toBe(false)
})
