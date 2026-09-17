import { expect, test, type Page, type Route } from '@playwright/test'

const OREUM_A = {
  id: 'oreum-a', name: '검수오름A', region: '제주 동부', difficulty: '쉬움',
  synthetic: true, altitudeMeters: 111, summary: '첫 번째 검수 오름',
}
const OREUM_B = {
  id: 'oreum-b', name: '검수오름B', region: '제주 서부', difficulty: '보통',
  synthetic: true, altitudeMeters: 222, summary: '두 번째 검수 오름',
}

async function mockSession(page: Page) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: true, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '오름이', hasAvatar: true },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
}

function detailFor(oreum: typeof OREUM_A, label: string, radiusMeters: number) {
  return {
    oreum,
    verificationPolicy: { pointId: `${oreum.id}-point`, label, radiusMeters, policyVersion: 1 },
    mapLocation: { latitude: 33.4, longitude: 126.5, label, radiusMeters },
  }
}

async function mockInitialOreum(page: Page, oreum = OREUM_A) {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [oreum] } }))
  await page.route(`**/api/v1/oreums/${oreum.id}`, route => route.fulfill({
    json: detailFor(oreum, `${oreum.name} 가상 정상`, 100),
  }))
}

async function mockSearchList(page: Page, items: Array<typeof OREUM_A>) {
  await page.route('**/api/v1/oreums?**', async (route: Route) => {
    const url = new URL(route.request().url())
    if (!url.searchParams.has('query')) return route.fallback()
    return route.fulfill({
      json: { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 },
    })
  })
}

test('lists search results with point details and selects another oreum for detail and API targets', async ({ page }) => {
  await mockSession(page)
  await mockInitialOreum(page)
  const challengeUrls: string[] = []
  await mockSearchList(page, [OREUM_A, OREUM_B])
  await page.route(`**/api/v1/oreums/${OREUM_B.id}`, route => route.fulfill({
    json: detailFor(OREUM_B, '서부 가상 정상', 80),
  }))
  await page.route(`**/api/v1/oreums/${OREUM_B.id}/location-challenges`, route => {
    challengeUrls.push(route.request().url())
    return route.fulfill({ json: { id: 'challenge-b', nonce: 'nonce-b' } })
  })
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => success({
          coords: { latitude: 33.4, longitude: 126.5, accuracy: 10, altitude: null, altitudeAccuracy: null, heading: null, speed: null },
          timestamp: Date.now(),
        } as GeolocationPosition),
      },
    })
  })
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 10, accuracyBucketMeters: 10 },
  }))

  await page.goto('/#explore')
  await expect(page.getByRole('heading', { name: OREUM_A.name })).toBeVisible()
  await expect(page.locator('.oreum-record dd', { hasText: '검수오름A 가상 정상 · 인증 반경 100m' })).toBeVisible()

  await page.getByRole('searchbox', { name: '오름 검색' }).fill('검수')
  await page.getByRole('button', { name: '오름 검색' }).click()

  const results = page.getByRole('list', { name: '오름 검색 결과' })
  await expect(results.getByRole('button', { name: /검수오름A/ })).toBeVisible()
  await expect(results.getByRole('button', { name: /검수오름B/ })).toBeVisible()
  await expect(results.getByText('제주 서부')).toBeVisible()
  await expect(results.getByText('보통')).toBeVisible()
  await expect(results.getByText('가상 오름').first()).toBeVisible()
  await expect(results.getByText('검수오름A 가상 정상 · 인증 반경 100m')).toBeVisible()
  await expect(results.getByText('서부 가상 정상 · 인증 반경 80m')).toBeVisible()

  await results.getByRole('button', { name: /검수오름B/ }).click()
  await expect(page.getByRole('heading', { name: OREUM_B.name })).toBeVisible()
  await expect(page.locator('.oreum-record p', { hasText: OREUM_B.summary })).toBeVisible()
  await expect(page.locator('.oreum-record dd', { hasText: '서부 가상 정상 · 인증 반경 80m' })).toBeVisible()

  await page.getByRole('button', { name: '이 오름 인증하기' }).click()
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect.poll(() => challengeUrls.some(url => url.includes(`/oreums/${OREUM_B.id}/`))).toBe(true)
})

test('shows truthful point failure on search results while keeping selection available', async ({ page }) => {
  await mockSession(page)
  await mockInitialOreum(page)
  await mockSearchList(page, [OREUM_A, OREUM_B])
  await page.route(`**/api/v1/oreums/${OREUM_B.id}`, route => route.fulfill({ status: 500 }))

  await page.goto('/#explore')
  await page.getByRole('searchbox', { name: '오름 검색' }).fill('검수')
  await page.getByRole('button', { name: '오름 검색' }).click()

  const results = page.getByRole('list', { name: '오름 검색 결과' })
  await expect(results.getByText('인증지점 정보를 불러오지 못함')).toBeVisible()
  await results.getByRole('button', { name: /검수오름B/ }).click()
  await expect(page.getByRole('heading', { name: OREUM_B.name })).toBeVisible()
  await expect(page.locator('.oreum-record dd', { hasText: '실제 인증 지점 정보 미제공' })).toBeVisible()
})

test('shows distinct loading empty error and retry states for search', async ({ page }) => {
  await mockSession(page)
  await mockInitialOreum(page)
  let release!: () => void
  const gate = new Promise<void>(resolve => { release = resolve })
  let searchRequests = 0
  await page.route('**/api/v1/oreums?**', async route => {
    const url = new URL(route.request().url())
    if (!url.searchParams.has('query')) return route.fallback()
    searchRequests += 1
    if (searchRequests === 1) {
      await gate
      return route.fulfill({ status: 500 })
    }
    if (searchRequests === 2) {
      return route.fulfill({
        json: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 },
      })
    }
    return route.fulfill({
      json: { items: [OREUM_B], page: 0, size: 20, totalItems: 1, totalPages: 1 },
    })
  })
  await page.route(`**/api/v1/oreums/${OREUM_B.id}`, route => route.fulfill({
    json: detailFor(OREUM_B, '서부 가상 정상', 80),
  }))

  await page.goto('/#explore')
  await page.getByRole('searchbox', { name: '오름 검색' }).fill('없는오름')
  await page.getByRole('button', { name: '오름 검색' }).click()

  const loading = page.getByRole('status').filter({ hasText: '오름 검색 중' })
  await expect(loading).toBeVisible()
  await expect(page.getByRole('heading', { name: '둘러볼 오름이 아직 없어요' })).toHaveCount(0)
  release()

  await expect(page.getByRole('alert').filter({ hasText: '오름 검색에 실패했어요' })).toBeVisible()
  await page.getByRole('button', { name: '검색 다시 시도' }).click()

  await expect(page.getByText('검색 결과가 없어요')).toBeVisible()
  await expect(page.getByRole('heading', { name: '둘러볼 오름이 아직 없어요' })).toHaveCount(0)
  await page.getByRole('button', { name: '검색 다시 시도' }).click()
  await expect(page.getByRole('button', { name: /검수오름B/ })).toBeVisible()
  await expect(page.getByText('서부 가상 정상 · 인증 반경 80m')).toBeVisible()
})

test('warns before switching oreum and resets only after confirmation', async ({ page }) => {
  await mockSession(page)
  await mockInitialOreum(page)
  await mockSearchList(page, [OREUM_A, OREUM_B])
  await page.route(`**/api/v1/oreums/${OREUM_B.id}`, route => route.fulfill({
    json: detailFor(OREUM_B, '서부 가상 정상', 80),
  }))
  await page.route(`**/api/v1/oreums/${OREUM_A.id}/location-challenges`, route =>
    route.fulfill({ json: { id: 'challenge-a', nonce: 'nonce-a' } }))
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => success({
          coords: { latitude: 33.4, longitude: 126.5, accuracy: 10, altitude: null, altitudeAccuracy: null, heading: null, speed: null },
          timestamp: Date.now(),
        } as GeolocationPosition),
      },
    })
  })
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 10, accuracyBucketMeters: 10 },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeVisible()

  const navigation = page.getByRole('navigation', { name: '주요 메뉴' })
  await navigation.getByRole('button', { name: '탐색', exact: true }).click()
  await page.getByRole('searchbox', { name: '오름 검색' }).fill('검수')
  await page.getByRole('button', { name: '오름 검색' }).click()
  await page.getByRole('button', { name: /검수오름B/ }).click()

  const confirm = page.getByRole('dialog', { name: '오름 변경 확인' })
  await expect(confirm).toBeVisible()
  await expect(confirm).toContainText('위치·사진 진행 상태가 초기화')
  await confirm.getByRole('button', { name: '변경 취소' }).click()
  await expect(confirm).toHaveCount(0)
  await navigation.getByRole('button', { name: '인증', exact: true }).click()
  await expect(page.getByRole('heading', { name: OREUM_A.name })).toBeVisible()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeVisible()

  await navigation.getByRole('button', { name: '탐색', exact: true }).click()
  await page.getByRole('button', { name: /검수오름B/ }).click()
  await page.getByRole('dialog', { name: '오름 변경 확인' }).getByRole('button', { name: '오름 변경하고 초기화' }).click()
  await expect(page.getByRole('heading', { name: OREUM_B.name })).toBeVisible()
  await page.getByRole('button', { name: '이 오름 인증하기' }).click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toHaveCount(0)
  await expect(page.getByRole('button', { name: /GPS 위치 확인 시작/ })).toBeVisible()
})

test('traps focus in the oreum switch dialog and restores the opener', async ({ page }) => {
  await mockSession(page)
  await mockInitialOreum(page)
  await mockSearchList(page, [OREUM_A, OREUM_B])
  await page.route(`**/api/v1/oreums/${OREUM_B.id}`, route => route.fulfill({
    json: detailFor(OREUM_B, '서부 가상 정상', 80),
  }))
  await page.route(`**/api/v1/oreums/${OREUM_A.id}/location-challenges`, route =>
    route.fulfill({ json: { id: 'challenge-a', nonce: 'nonce-a' } }))
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => success({
          coords: { latitude: 33.4, longitude: 126.5, accuracy: 10, altitude: null, altitudeAccuracy: null, heading: null, speed: null },
          timestamp: Date.now(),
        } as GeolocationPosition),
      },
    })
  })
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 10, accuracyBucketMeters: 10 },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeVisible()

  await page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '탐색', exact: true }).click()
  await page.getByRole('searchbox', { name: '오름 검색' }).fill('검수')
  await page.getByRole('button', { name: '오름 검색' }).click()
  const switchTarget = page.getByRole('button', { name: /검수오름B/ })
  await switchTarget.click()

  const dialog = page.getByRole('dialog', { name: '오름 변경 확인' })
  const cancel = dialog.getByRole('button', { name: '변경 취소' })
  const confirm = dialog.getByRole('button', { name: '오름 변경하고 초기화' })
  await expect(cancel).toBeFocused()

  await page.keyboard.press('Tab')
  await expect(confirm).toBeFocused()
  await page.keyboard.press('Tab')
  await expect(cancel).toBeFocused()
  await page.keyboard.press('Shift+Tab')
  await expect(confirm).toBeFocused()
  await page.keyboard.press('Escape')
  await expect(dialog).toHaveCount(0)
  await expect(switchTarget).toBeFocused()
  await expect(page.getByRole('heading', { name: OREUM_A.name })).toBeVisible()
})

test('ignores delayed A GPS and detail responses after switching to B', async ({ page }) => {
  await mockSession(page)
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM_A] } }))

  let releaseADetail!: () => void
  const aDetailGate = new Promise<void>(resolve => { releaseADetail = resolve })
  let aDetailServes = 0
  await page.route(`**/api/v1/oreums/${OREUM_A.id}`, async route => {
    aDetailServes += 1
    if (aDetailServes === 1) {
      await aDetailGate
      return route.fulfill({ json: detailFor(OREUM_A, '지연된 A 정상', 50) })
    }
    return route.fulfill({ json: detailFor(OREUM_A, '검수오름A 가상 정상', 100) })
  })
  await page.route(`**/api/v1/oreums/${OREUM_B.id}`, route => route.fulfill({
    json: detailFor(OREUM_B, '서부 가상 정상', 80),
  }))
  await mockSearchList(page, [OREUM_A, OREUM_B])

  let releaseAChallenge!: () => void
  const aChallengeGate = new Promise<void>(resolve => { releaseAChallenge = resolve })
  let releaseBChallenge!: () => void
  const bChallengeGate = new Promise<void>(resolve => { releaseBChallenge = resolve })
  let aChallengeCount = 0
  let bChallengeCount = 0
  await page.route(`**/api/v1/oreums/${OREUM_A.id}/location-challenges`, async route => {
    aChallengeCount += 1
    await aChallengeGate
    return route.fulfill({ json: { id: 'challenge-a-late', nonce: 'nonce-a-late' } })
  })
  await page.route(`**/api/v1/oreums/${OREUM_B.id}/location-challenges`, async route => {
    bChallengeCount += 1
    await bChallengeGate
    return route.fulfill({ json: { id: 'challenge-b', nonce: 'nonce-b' } })
  })
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => success({
          coords: { latitude: 33.4, longitude: 126.5, accuracy: 10, altitude: null, altitudeAccuracy: null, heading: null, speed: null },
          timestamp: Date.now(),
        } as GeolocationPosition),
      },
    })
  })
  let decisionCount = 0
  await page.route('**/api/v1/location-decisions', route => {
    decisionCount += 1
    return route.fulfill({
      json: { verdict: 'QUALIFIED', distanceBucketMeters: 10, accuracyBucketMeters: 10 },
    })
  })

  await page.goto('/')
  await expect(page.getByRole('heading', { name: OREUM_A.name })).toBeVisible()

  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByRole('button', { name: /GPS 위치 측정 중/ })).toBeDisabled()
  await expect.poll(() => aChallengeCount).toBe(1)

  await page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '탐색', exact: true }).click()
  await page.getByRole('searchbox', { name: '오름 검색' }).fill('검수')
  await page.getByRole('button', { name: '오름 검색' }).click()
  await page.getByRole('button', { name: /검수오름B/ }).click()
  await page.getByRole('dialog', { name: '오름 변경 확인' }).getByRole('button', { name: '오름 변경하고 초기화' }).click()

  await expect(page.getByRole('heading', { name: OREUM_B.name })).toBeVisible()
  await expect(page.locator('.oreum-record dd', { hasText: '서부 가상 정상 · 인증 반경 80m' })).toBeVisible()
  await page.getByRole('button', { name: '이 오름 인증하기' }).click()
  const startB = page.getByRole('button', { name: /GPS 위치 확인 시작/ })
  await expect(startB).toBeVisible()
  await expect(startB).toBeEnabled()

  await startB.click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  const measuringB = page.getByRole('button', { name: /GPS 위치 측정 중/ })
  await expect(measuringB).toBeVisible()
  await expect(measuringB).toBeDisabled()
  await expect.poll(() => bChallengeCount).toBe(1)
  expect(decisionCount).toBe(0)

  releaseADetail()
  releaseAChallenge()
  await expect.poll(() => aChallengeCount).toBe(1)
  await expect(page.getByRole('heading', { name: OREUM_B.name })).toBeVisible()
  await expect(page.getByText('지연된 A 정상')).toHaveCount(0)
  await expect(page.getByRole('button', { name: /GPS 위치 측정 중/ })).toBeDisabled()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toHaveCount(0)
  expect(bChallengeCount).toBe(1)
  expect(decisionCount).toBe(0)

  releaseBChallenge()
  await expect.poll(() => decisionCount).toBe(1)
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeVisible()
  expect(aChallengeCount).toBe(1)
  expect(bChallengeCount).toBe(1)
})
