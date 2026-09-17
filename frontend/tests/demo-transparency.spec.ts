import { expect, test, type Page } from '@playwright/test'

const SYNTHETIC_OREUM = {
  id: 'oreum-1', name: '검수가상오름', region: '제주 설정 지역', difficulty: '쉬움',
  altitudeMeters: 123, summary: '합성 데이터로 만든 검수용 오름', synthetic: true,
}

async function stubSession(page: Page, options: { oauthEnabled: boolean; signedIn?: boolean; mapsEnabled?: boolean }) {
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: {
    kakao: { oauthEnabled: options.oauthEnabled, maps: { enabled: options.mapsEnabled ?? false, javascriptKey: null } },
  } }))
  await page.route('**/api/v1/me/profile', route => options.signedIn
    ? route.fulfill({ json: { userRef: 'member-1', displayName: '아주 긴 이름을 가진 검수 회원', hasAvatar: true } })
    : route.fulfill({ status: 401 }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
}

async function expectPersistentDisclosure(page: Page) {
  const disclosure = page.getByRole('note', { name: '데모 안내' })
  await expect(disclosure).toContainText('합성 데이터 데모')
  await expect(disclosure).toContainText('실제 탐방·안전 안내가 아닙니다.')
}

test('keeps the synthetic-data disclosure visible while loading with OAuth enabled', async ({ page }) => {
  await stubSession(page, { oauthEnabled: true })
  await page.route('**/api/v1/oreums?size=1', async route => {
    await new Promise(resolve => setTimeout(resolve, 2_000))
    await route.fulfill({ json: { items: [] } })
  })

  await page.goto('/')

  await expect(page.getByText('오름 정보를 불러오는 중…')).toBeVisible()
  await expect(page.getByRole('link', { name: '카카오로 시작하기' })).toBeVisible()
  await expectPersistentDisclosure(page)
})

test('keeps the synthetic-data disclosure visible on errors with OAuth disabled', async ({ page }) => {
  await stubSession(page, { oauthEnabled: false })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ status: 503 }))

  await page.goto('/')

  await expect(page.getByRole('heading', { name: '오름 정보를 불러오지 못했어요' })).toBeVisible()
  await expectPersistentDisclosure(page)
})

test('labels a signed-in synthetic oreum and its demo verification point', async ({ page }) => {
  await stubSession(page, { oauthEnabled: true, signedIn: true, mapsEnabled: true })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [SYNTHETIC_OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: {
    oreum: SYNTHETIC_OREUM,
    mapLocation: { latitude: 33.5, longitude: 126.5, label: '가상 정상', radiusMeters: 100 },
  } }))

  await page.goto('/')

  await expect(page.getByText('아주 긴 이름을 가진 검수 회원 님')).toBeVisible()
  await expect(page.getByText('가상 오름', { exact: true }).first()).toBeVisible()
  await expect(page.getByRole('heading', { name: '가상 인증 지점' })).toBeVisible()
  await page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '탐색', exact: true }).click()
  await expect(page.getByText('가상 설정 고도 123m')).toBeVisible()
  await expectPersistentDisclosure(page)
})

test('does not attach per-item virtual labels to a future non-synthetic oreum', async ({ page }) => {
  const nonSyntheticOreum = { ...SYNTHETIC_OREUM, name: '검수오름', synthetic: false }
  await stubSession(page, { oauthEnabled: false, mapsEnabled: true })
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [nonSyntheticOreum] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: {
    oreum: nonSyntheticOreum,
    mapLocation: { latitude: 33.5, longitude: 126.5, label: '정상', radiusMeters: 100 },
  } }))

  await page.goto('/')

  await expect(page.getByText(/가상 오름|가상 인증 지점/)).toHaveCount(0)
  await expect(page.getByRole('heading', { name: '오름 인증 지점' })).toBeVisible()
  await expectPersistentDisclosure(page)
})

for (const width of [360, 390]) {
  test(`keeps the disclosure separate from signed-in controls at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 })
    await stubSession(page, { oauthEnabled: true, signedIn: true })
    await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [SYNTHETIC_OREUM] } }))
    await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: {
      oreum: SYNTHETIC_OREUM,
      mapLocation: { latitude: 33.5, longitude: 126.5, label: '가상 정상', radiusMeters: 100 },
    } }))

    await page.goto('/')

    const disclosure = page.getByRole('note', { name: '데모 안내' })
    const account = page.locator('.demo')
    const [disclosureBox, accountBox] = await Promise.all([disclosure.boundingBox(), account.boundingBox()])
    expect(disclosureBox).not.toBeNull()
    expect(accountBox).not.toBeNull()
    expect((disclosureBox?.y ?? 0) + (disclosureBox?.height ?? 0)).toBeLessThanOrEqual(accountBox?.y ?? 0)
    expect(await disclosure.evaluate(element => element.scrollWidth <= element.clientWidth && element.scrollHeight <= element.clientHeight)).toBe(true)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })
}
