import { expect, test, type Page } from '@playwright/test'

async function reachPhotoStep(page: Page) {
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
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({
    json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
  }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.locator('#photos')).toBeVisible()
  await page.locator('#photos').setInputFiles({
    name: 'cover.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('fake-jpeg'),
  })
}

test('shows retention notice before photo submission with policy facts', async ({ page }) => {
  await reachPhotoStep(page)

  const notice = page.getByTestId('photo-retention-notice')
  const submit = page.getByRole('button', { name: '사진 제출' })
  await expect(notice).toBeVisible()
  await expect(notice).toContainText(/인증|판정|기록/)
  await expect(notice).toContainText(/비공개/)
  await expect(notice).toContainText(/EXIF/)
  await expect(notice).toContainText(/7\s*일/)
  await expect(notice).toContainText(/30\s*일/)
  await expect(notice).toContainText(/개별\s*사진.*삭제|문의.*접수.*화면.*제공하지\s*않/)
  await expect(notice).toContainText(/업로드\s*7\s*일\s*후\s*만료|정기\s*정리.*삭제/)
  await expect(notice).not.toContainText(/@/)
  await expect(notice).not.toContainText(/DELETE\s*\/api\/v1\/me|계정\s*탈퇴|API\s*전용/)
  await expect(notice).not.toContainText(/즉시\s*삭제|수동\s*삭제/)

  const placement = await page.evaluate(async () => {
    await document.fonts.ready
    const noticeElement = document.querySelector('[data-testid="photo-retention-notice"]')
    const submitElement = Array.from(document.querySelectorAll('button'))
      .find(button => button.textContent?.trim() === '사진 제출')
    if (!noticeElement || !submitElement) return null
    const noticeRect = noticeElement.getBoundingClientRect()
    const submitRect = submitElement.getBoundingClientRect()
    return {
      noticePrecedesSubmit: Boolean(noticeElement.compareDocumentPosition(submitElement) & Node.DOCUMENT_POSITION_FOLLOWING),
      gap: submitRect.top - noticeRect.bottom,
    }
  })
  expect(placement).not.toBeNull()
  expect(placement?.noticePrecedesSubmit).toBe(true)
  expect(placement?.gap).toBeGreaterThanOrEqual(0)
})

test('opens the retention disclosure with keyboard', async ({ page }) => {
  await reachPhotoStep(page)

  const details = page.locator('[data-testid="photo-retention-notice"] details')
  const summary = details.locator('summary')
  await expect(details).not.toHaveAttribute('open', '')
  await summary.focus()
  await expect(summary).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(details).toHaveAttribute('open', '')
  await expect(details).toContainText(/목적|용도/)
  await expect(details).toContainText(/인증\s*처리\s*감사\s*이력은\s*30\s*일/)
  await expect(details).toContainText(/개별\s*사진.*삭제|문의.*접수.*화면.*제공하지\s*않/)
  await expect(details).toContainText(/업로드\s*7\s*일\s*후\s*만료/)
  await expect(details).toContainText(/정기\s*정리.*삭제/)
  await expect(details).not.toContainText(/비식별|DELETE\s*\/api\/v1\/me|계정\s*탈퇴/)
})

for (const width of [360, 390]) {
  test(`keeps the retention disclosure readable without overflow at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 })
    await reachPhotoStep(page)

    const notice = page.getByTestId('photo-retention-notice')
    const summary = notice.locator('summary')
    await expect(notice).toBeVisible()
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
    await expect.poll(async () => (await summary.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44)
    await summary.click()
    await expect(notice.locator('details')).toHaveAttribute('open', '')
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false)
    expect(await notice.evaluate(element => element.scrollWidth <= element.clientWidth + 1)).toBe(true)
  })
}
