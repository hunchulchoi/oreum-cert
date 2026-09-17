import { expect, test, type Page } from '@playwright/test'

const OREUM = { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }

async function stubApp(page: Page) {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { oreum: OREUM, mapLocation: { latitude: 33.52, longitude: 126.83, label: '정상', radiusMeters: 100 } },
  }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } } }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true } }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
}

async function stubLocation(page: Page, verdict: 'QUALIFIED' | 'REVIEW_REQUIRED') {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (success: PositionCallback) => success({
        coords: { latitude: 33.52, longitude: 126.83, accuracy: 10 }, timestamp: Date.now(),
      } as GeolocationPosition) },
    })
  })
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({ json: { id: 'challenge-1', nonce: 'nonce-1' } }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({ json: {
    verdict,
    distanceBucketMeters: verdict === 'QUALIFIED' ? 20 : 100,
  } }))
}

test('bottom navigation has exact names, hidden icons, keyboard behavior, and visible focus', async ({ page }) => {
  await stubApp(page)
  await page.goto('/#certification')

  const navigation = page.getByRole('navigation', { name: '주요 메뉴' })
  const certification = navigation.getByRole('button', { name: '인증', exact: true })
  const record = navigation.getByRole('button', { name: '내 기록', exact: true })
  await expect(navigation.getByRole('button', { name: '탐색', exact: true })).toBeVisible()
  await expect(navigation.getByRole('button', { name: '앨범', exact: true })).toBeVisible()
  await expect(navigation.getByRole('button', { name: '기록하기', exact: true })).toHaveCount(0)
  await expect(certification).toHaveAttribute('type', 'button')
  await expect(record).toHaveAttribute('type', 'button')
  await expect(certification).toHaveAttribute('aria-current', 'page')
  const navigationIcons = navigation.locator('.nav-icon')
  await expect(navigationIcons).toHaveCount(4)
  for (const icon of await navigationIcons.all()) await expect(icon).toHaveAttribute('aria-hidden', 'true')

  await page.locator('body').focus()
  await page.keyboard.press('Shift+Tab')
  await expect(record).toBeFocused()
  expect(await record.evaluate(element => getComputedStyle(element).outlineStyle)).not.toBe('none')
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/#record$/)
  await expect(record).toHaveAttribute('aria-current', 'page')

  await certification.focus()
  await page.keyboard.press('Space')
  await expect(page).toHaveURL(/#certification$/)
  await expect(certification).toHaveAttribute('aria-current', 'page')
})

for (const width of [360, 390]) {
  test(`bottom navigation keeps 44px touch targets at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 })
    await stubApp(page)
    await page.goto('/')

    for (const button of await page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button').all()) {
      const box = await button.boundingBox()
      expect(box?.width ?? 0).toBeGreaterThanOrEqual(44)
      expect(box?.height ?? 0).toBeGreaterThanOrEqual(44)
    }
  })
}

test('progress and unmeasured GPS result expose concise semantic status', async ({ page }) => {
  await stubApp(page)
  await page.goto('/')

  const progress = page.getByRole('list', { name: '인증 진행 상황' })
  await expect(progress.getByRole('listitem')).toHaveCount(3)
  await expect(progress.getByRole('listitem').first()).toContainText('GPS 위치 확인진행 전')
  await expect(progress.getByRole('listitem').nth(2)).toContainText('인증 접수 결과')
  await expect(progress.getByRole('listitem').first()).toHaveAttribute('aria-current', 'step')
  for (const decoration of await progress.locator('.step-icon, .step-number').all()) {
    await expect(decoration).toHaveAttribute('aria-hidden', 'true')
  }
  await expect(page.locator('.step-line')).toHaveAttribute('aria-hidden', 'true')

  const result = page.getByTestId('gps-announcement')
  await expect(result).toHaveAttribute('aria-atomic', 'true')
  await expect(result).toHaveText(/데모 위치 판정 측정 전\./)
  await expect(page.locator('.result .info')).toHaveAttribute('aria-hidden', 'true')
  for (const visual of await page.locator('.result .result-visual').all()) {
    await expect(visual).toHaveAttribute('aria-hidden', 'true')
  }
})

for (const [verdict, resultText] of [
  ['QUALIFIED', '데모 위치 판정 적합. 거리 약 20미터.'],
  ['REVIEW_REQUIRED', '데모 위치 판정 검토 필요. 거리 약 100미터. 자동 판정 기준을 충족하지 못했습니다. 현장 사진을 첨부해 주세요.'],
] as const) {
  test(`${verdict} exposes one GPS announcement and the current photo step`, async ({ page }) => {
    await stubApp(page)
    await stubLocation(page, verdict)
    await page.goto('/')
    await page.getByRole('button', { name: 'GPS 위치 확인 시작' }).click()
    await page.getByRole('button', { name: '위치 권한 요청하기' }).click()

    await expect(page.locator('.flow-header__step')).toHaveText('2/3')
    await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeVisible()
    const announcements = page.getByTestId('gps-announcement')
    await expect(announcements).toHaveCount(1)
    await expect(announcements).toHaveText(resultText)
  })
}
