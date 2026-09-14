import { expect, test, type Page } from '@playwright/test'

const OREUM = {
  id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움',
  altitudeMeters: 123, summary: '검수용 오름',
}

async function mockSession(page: Page) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
}

async function expectNoExampleOreum(page: Page) {
  await expect(page.getByText('새별오름')).toHaveCount(0)
  await expect(page.getByText('해발 519m')).toHaveCount(0)
  await expect(page.getByText('약 1~2시간')).toHaveCount(0)
  await expect(page.getByText('정상 부근')).toHaveCount(0)
  await expect(page.getByRole('button', { name: /인증 지점 확인/ })).toHaveCount(0)
}

test('shows a truthful loading state until the oreum API responds', async ({ page }) => {
  await mockSession(page)
  let releaseResponse!: () => void
  const responseGate = new Promise<void>(resolve => { releaseResponse = resolve })
  await page.route('**/api/v1/oreums?size=1', async route => {
    await responseGate
    await route.fulfill({ json: { items: [OREUM] } })
  })

  await page.goto('/')

  const loadingState = page.getByRole('status').filter({ hasText: '오름 정보를 불러오는 중' })
  await expect(loadingState).toBeVisible()
  await expect(loadingState).toHaveAttribute('aria-busy', 'true')
  await expect(page.locator('.oreum-state__skeleton')).toBeVisible()
  await expectNoExampleOreum(page)

  releaseResponse()
  await expect(page.getByRole('heading', { name: OREUM.name })).toBeVisible()
  await expect(page.getByText('인증 지점 미제공')).toBeVisible()
  await expect(page.getByText('소요 시간 미제공')).toBeVisible()
})

test('shows an empty state and can discover an oreum on retry', async ({ page }) => {
  await mockSession(page)
  let requests = 0
  await page.route('**/api/v1/oreums?size=1', route => {
    requests += 1
    return route.fulfill({ json: { items: requests === 1 ? [] : [OREUM] } })
  })

  await page.goto('/')

  await expect(page.getByRole('heading', { name: '둘러볼 오름이 아직 없어요' })).toBeVisible()
  await expect(page.getByText('등록된 오름이 있는지 다시 찾아보세요.')).toBeVisible()
  await expectNoExampleOreum(page)
  await page.getByRole('button', { name: '오름 다시 찾기' }).click()
  await expect(page.getByRole('heading', { name: OREUM.name })).toBeVisible()
  expect(requests).toBe(2)
})

test('explains a server failure and retries in page', async ({ page }) => {
  await mockSession(page)
  let requests = 0
  await page.route('**/api/v1/oreums?size=1', route => {
    requests += 1
    return requests === 1
      ? route.fulfill({ status: 500 })
      : route.fulfill({ json: { items: [OREUM] } })
  })

  await page.goto('/')

  await expect(page.getByRole('heading', { name: '오름 정보를 불러오지 못했어요' })).toBeVisible()
  await expect(page.getByText('서버가 오름 정보를 응답하지 못했습니다.')).toBeVisible()
  await expectNoExampleOreum(page)
  await page.getByRole('button', { name: '오름 다시 불러오기' }).click()
  await expect(page.getByRole('heading', { name: OREUM.name })).toBeVisible()
})

test('rejects malformed JSON without presenting fallback facts', async ({ page }) => {
  await mockSession(page)
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    status: 200, contentType: 'application/json', body: '{"items":',
  }))

  await page.goto('/')

  await expect(page.getByRole('heading', { name: '오름 정보를 불러오지 못했어요' })).toBeVisible()
  await expect(page.getByText('받은 오름 정보를 확인할 수 없습니다.')).toBeVisible()
  await expect(page.getByRole('button', { name: '오름 다시 불러오기' })).toBeVisible()
  await expectNoExampleOreum(page)
})

test('rejects an invalid oreum shape instead of partially rendering it', async ({ page }) => {
  await mockSession(page)
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ ...OREUM, altitudeMeters: '123' }] },
  }))

  await page.goto('/')

  await expect(page.getByText('받은 오름 정보를 확인할 수 없습니다.')).toBeVisible()
  await expect(page.getByText(OREUM.name)).toHaveCount(0)
  await expectNoExampleOreum(page)
})

test('keeps profile and integration results when the oreum request fails', async ({ page }) => {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '오름이' },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ status: 500 }))

  await page.goto('/')

  await expect(page.getByText('오름이 님')).toBeVisible()
  await expect(page.getByRole('button', { name: '로그아웃' })).toBeVisible()
  await expect(page.getByText('서버가 오름 정보를 응답하지 못했습니다.')).toBeVisible()
})

test('applies integration settings while the oreum request is still pending', async ({ page }) => {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))
  await page.route('**/api/v1/oreums?size=1', () => new Promise(() => undefined))

  await page.goto('/')

  await expect(page.getByRole('link', { name: '카카오로 시작하기' })).toBeVisible()
  await expect(page.getByRole('status').filter({ hasText: '오름 정보를 불러오는 중' })).toBeVisible()
})

test('falls back to discovery only when a selected oreum is stale', async ({ page }) => {
  await mockSession(page)
  await page.route('**/api/v1/oreums/stale', route => route.fulfill({ status: 404 }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))

  await page.goto('/?oreum=stale')

  await expect(page.getByRole('heading', { name: OREUM.name })).toBeVisible()
})

test('does not hide a selected oreum server failure behind the featured list', async ({ page }) => {
  await mockSession(page)
  let listRequests = 0
  await page.route('**/api/v1/oreums/broken', route => route.fulfill({ status: 500 }))
  await page.route('**/api/v1/oreums?size=1', route => {
    listRequests += 1
    return route.fulfill({ json: { items: [OREUM] } })
  })

  await page.goto('/?oreum=broken')

  await expect(page.getByText('서버가 오름 정보를 응답하지 못했습니다.')).toBeVisible()
  expect(listRequests).toBe(0)
})

test('prevents duplicate retry requests and exposes a touch-sized retry control', async ({ page }) => {
  await mockSession(page)
  let requests = 0
  await page.route('**/api/v1/oreums?size=1', async route => {
    requests += 1
    if (requests === 1) return route.fulfill({ status: 500 })
    await new Promise(resolve => setTimeout(resolve, 300))
    return route.fulfill({ json: { items: [OREUM] } })
  })

  await page.goto('/')
  const retry = page.getByRole('button', { name: '오름 다시 불러오기' })
  await expect(retry).toBeVisible()
  expect((await retry.boundingBox())?.height).toBeGreaterThanOrEqual(44)
  await retry.evaluate(button => {
    button.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    button.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  })
  await expect(page.getByRole('heading', { name: OREUM.name })).toBeVisible()
  expect(requests).toBe(2)
})

test('resumes authenticated progress after an oreum retry succeeds', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('oreum.auth-resume', JSON.stringify({ step: 'LOCATION' }))
  })
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '오름이' },
  }))
  let historyRequests = 0
  await page.route('**/api/v1/me/verifications', route => {
    historyRequests += 1
    return route.fulfill({ json: [] })
  })
  let oreumRequests = 0
  await page.route('**/api/v1/oreums?size=1', route => {
    oreumRequests += 1
    return oreumRequests === 1
      ? route.fulfill({ status: 500 })
      : route.fulfill({ json: { items: [OREUM] } })
  })

  await page.goto('/')
  await page.getByRole('button', { name: '오름 다시 불러오기' }).click()

  await expect(page.getByText('로그인이 복구되었습니다. 위치를 다시 확인해 주세요.')).toBeVisible()
  expect(historyRequests).toBe(1)
})
