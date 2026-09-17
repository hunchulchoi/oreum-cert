import { expect, test, type Page } from '@playwright/test'

const OREUM = { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }
const RECORD = {
  verificationId: 'verification-1', oreumId: OREUM.id, status: 'APPROVED', reason: null,
  updatedAt: '2026-09-14T10:00:00Z',
  location: { verdict: 'QUALIFIED', reasonCode: null, distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1, policyVersion: 1 },
  album: { photos: [{ photoId: 'photo-1', cover: true, contentType: 'image/jpeg' }] },
}

async function stubApp(page: Page, records: typeof RECORD[] = []) {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { oreum: OREUM, mapLocation: { latitude: 33.52, longitude: 126.83, label: '정상', radiusMeters: 100 } },
  }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } } }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true } }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: records }))
}

test('shows only functional navigation and explains an unavailable record', async ({ page }) => {
  await stubApp(page)
  await page.goto('/#certification')
  await expect(page).toHaveTitle('오름 인증 | OREUM CERT')

  const navigation = page.getByRole('navigation', { name: '주요 메뉴' })
  await expect(navigation.getByRole('button')).toHaveCount(4)
  await expect(navigation.getByText('나의 오름')).toHaveCount(0)
  await expect(navigation.getByText('더보기')).toHaveCount(0)
  await expect(navigation.getByRole('button', { name: '인증', exact: true })).toHaveAttribute('aria-current', 'page')

  await navigation.getByRole('button', { name: '내 기록', exact: true }).click()
  await expect(page).toHaveURL(/#record$/)
  await expect(page).toHaveTitle('인증 기록 | OREUM CERT')
  await expect(page.getByText('아직 인증 기록이 없어요. 오름 인증을 완료하면 이곳에 표시됩니다.')).toBeVisible()
  await expect(navigation.getByRole('button', { name: '내 기록', exact: true })).toHaveAttribute('aria-current', 'page')

  await navigation.getByRole('button', { name: '내 기록', exact: true }).click()
  await page.goBack()
  await expect(page).toHaveURL(/#certification$/)
  await expect(page).toHaveTitle('오름 인증 | OREUM CERT')

  await expect(page.getByText('아직 인증 기록이 없어요.')).toHaveCount(0)
})

test('opens a record route and its detail dialog, then closes with browser back', async ({ page }) => {
  await stubApp(page, [RECORD])
  await page.goto('/#certification')
  const recordButton = page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '내 기록', exact: true })
  await recordButton.click()

  await expect(page).toHaveURL(/#record$/)
  await expect(page).toHaveTitle('인증 기록 | OREUM CERT')
  await expect(page.getByRole('button', { name: /검수오름/ })).toBeVisible()

  await page.getByRole('button', { name: /검수오름/ }).click()
  await expect(page.getByRole('dialog', { name: '내 인증 기록' })).toBeVisible()
  await page.goBack()
  await expect(page).toHaveURL(/#certification$/)
  await expect(page).toHaveTitle('오름 인증 | OREUM CERT')
  await expect(page.getByRole('dialog', { name: '내 인증 기록' })).toHaveCount(0)

  await page.goForward()
  await expect(page).toHaveURL(/#record$/)
  await expect(page).toHaveTitle('인증 기록 | OREUM CERT')
  await expect(page.getByRole('button', { name: /검수오름/ })).toBeVisible()
})

test('supports direct record URLs and refresh', async ({ page }) => {
  await stubApp(page, [RECORD])
  await page.goto('/#record')
  await expect(page).toHaveTitle('인증 기록 | OREUM CERT')
  await expect(page.getByRole('button', { name: /검수오름/ })).toBeVisible()
  await expect(page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '내 기록', exact: true })).toHaveAttribute('aria-current', 'page')

  await page.reload()
  await expect(page).toHaveURL(/#record$/)
  await expect(page).toHaveTitle('인증 기록 | OREUM CERT')
  await expect(page.getByRole('button', { name: /검수오름/ })).toBeVisible()
})

test('keeps the record title when a direct record route is loading or unavailable', async ({ page }) => {
  let finishOreum!: () => Promise<void>
  await page.route('**/api/v1/oreums?size=1', route => new Promise<void>(resolve => {
    finishOreum = async () => { await route.fulfill({ status: 503 }); resolve() }
  }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } } }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ status: 401 }))

  await page.goto('/#record')
  await expect(page.getByText('오름 정보를 불러온 뒤 인증 기록을 확인할 수 있어요.')).toBeVisible()
  await expect(page).toHaveTitle('인증 기록 | OREUM CERT')

  await finishOreum()
  await expect(page.getByText('오름 정보를 불러오지 못해 인증 기록을 확인할 수 없어요.')).toBeVisible()
  await expect(page).toHaveTitle('인증 기록 | OREUM CERT')
})

test('record detail dialog closes on escape and restores trigger focus', async ({ page }) => {
  await stubApp(page, [RECORD])
  await page.goto('/#record')
  const row = page.getByRole('button', { name: /검수오름/ })
  await expect(row).toBeVisible()
  await row.click()
  await expect(page.getByRole('dialog', { name: '내 인증 기록' })).toBeVisible()

  await page.keyboard.press('Escape')

  await expect(page).toHaveURL(/#certification$/)
  await expect(page.getByRole('dialog', { name: '내 인증 기록' })).toHaveCount(0)
  await expect(page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '인증', exact: true })).toBeFocused()
})
