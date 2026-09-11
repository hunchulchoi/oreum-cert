import { expect, test } from '@playwright/test'

test('shows a recoverable modal when the browser denies location permission', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (_success: PositionCallback, failure: PositionErrorCallback) => failure({ code: 1 } as GeolocationPositionError),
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

  const dialog = page.getByRole('dialog', { name: '위치 권한이 필요해요' })
  await expect(dialog).toBeVisible()
  await expect(page.getByRole('button', { name: '다시 시도하기' })).toBeVisible()
  await expect(page.locator(':focus')).toHaveAttribute('aria-label', '안내 닫기')

  await page.keyboard.press('Escape')
  await expect(dialog).toBeHidden()
})
