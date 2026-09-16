import { expect, test, type Locator, type Page } from '@playwright/test'

const OREUM = {
  id: 'oreum-1', name: '아주 긴 이름을 가진 검수용 오름입니다', region: '제주특별자치도',
  difficulty: '보통', synthetic: true, altitudeMeters: 123,
  summary: '긴 이름과 설명에서도 핵심 정보와 행동이 분명해야 합니다.',
}

async function stubReadyApp(page: Page) {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({ json: {
    oreum: OREUM,
    mapLocation: { latitude: 33.5, longitude: 126.5, label: '가상 정상', radiusMeters: 100 },
  } }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: {
    kakao: { oauthEnabled: true, maps: { enabled: true, javascriptKey: null } },
  } }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ json: { userRef: 'member-1', displayName: '검수 회원', hasAvatar: true } }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
}

async function box(locator: Locator) {
  const value = await locator.boundingBox()
  expect(value).not.toBeNull()
  return value!
}

async function expectCertificationFlowDomOrder(page: Page) {
  const order = await page.locator('.hero-frame').evaluate((hero) =>
    [...hero.querySelectorAll('.oreum-record, .result, .primary-action, .dial, .map-section, .steps')]
      .map(element => [...element.classList].find(name => ['oreum-record', 'result', 'primary-action', 'dial', 'map-section', 'steps'].includes(name))),
  )
  expect(order).toEqual(['oreum-record', 'result', 'primary-action', 'dial', 'map-section', 'steps'])
}

test('puts the ready mobile action before decorative and map content in the first viewport', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await stubReadyApp(page)
  await page.goto('/')

  await expectCertificationFlowDomOrder(page)

  const [card, result, action, dial, map, navigation] = await Promise.all([
    box(page.locator('.oreum-record')),
    box(page.locator('.result')),
    box(page.getByRole('button', { name: 'GPS 위치 확인 시작' })),
    box(page.locator('.dial')),
    box(page.locator('.map-section')),
    box(page.getByRole('navigation', { name: '주요 메뉴' })),
  ])

  expect(card.y + card.height).toBeLessThanOrEqual(result.y)
  expect(result.y + result.height).toBeLessThanOrEqual(action.y)
  expect(action.y + action.height).toBeLessThanOrEqual(844)
  expect(action.y + action.height).toBeLessThanOrEqual(dial.y)
  expect(action.y + action.height).toBeLessThanOrEqual(map.y)
  expect(action.y + action.height).toBeLessThanOrEqual(navigation.y)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

test('keeps desktop DOM and visual flow in certification priority order', async ({ page }) => {
  await page.setViewportSize({ width: 1024, height: 1200 })
  await stubReadyApp(page)
  await page.goto('/')

  await expectCertificationFlowDomOrder(page)
  const [card, result, action, dial] = await Promise.all([
    box(page.locator('.oreum-record')),
    box(page.locator('.result')),
    box(page.getByRole('button', { name: 'GPS 위치 확인 시작' })),
    box(page.locator('.dial')),
  ])

  expect(card.y).toBeLessThanOrEqual(result.y)
  expect(result.y + result.height).toBeLessThanOrEqual(action.y)
  expect(action.y + action.height).toBeLessThanOrEqual(dial.y)
  expect(card.height).toBeLessThanOrEqual(450)
  expect(result.height).toBeGreaterThanOrEqual(100)
  expect(result.height).toBeLessThanOrEqual(160)
  expect(action.height).toBeGreaterThanOrEqual(70)
  expect(action.height).toBeLessThanOrEqual(100)
  expect(action.width).toBeGreaterThanOrEqual(700)
  expect(action.width).toBeLessThanOrEqual(800)
  for (const gap of [result.y - (card.y + card.height), action.y - (result.y + result.height), dial.y - (action.y + action.height)]) {
    expect(gap).toBeGreaterThanOrEqual(12)
    expect(gap).toBeLessThanOrEqual(28)
  }
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

for (const width of [360, 390]) {
  test(`avoids orphaned Korean sentence endings at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 844 })
    await stubReadyApp(page)
    await page.goto('/')

    for (const selector of ['.demo-disclosure span', '.oreum-record h1', '.result b', '.result .result-visual p', '.steps-heading p', '.privacy']) {
      const lines = await page.locator(selector).evaluate(element => {
        const node = element.firstChild
        if (!node) return []
        const grouped = new Map<number, { width: number, text: string }>()
        for (let index = 0; index < node.textContent!.length; index += 1) {
          const range = document.createRange()
          range.setStart(node, index)
          range.setEnd(node, index + 1)
          const rect = range.getBoundingClientRect()
          const top = Math.round(rect.top)
          const line = grouped.get(top) ?? { width: 0, text: '' }
          line.width += rect.width
          line.text += node.textContent![index]
          grouped.set(top, line)
        }
        return [...grouped.values()]
      })
      expect(lines.length).toBeGreaterThan(0)
      const lastLine = lines.at(-1)!
      expect(lastLine.width, `${selector} final line: ${lastLine.text}`).toBeGreaterThanOrEqual(30)
      expect(lastLine.text.replace(/[^가-힣A-Za-z0-9]/g, '').length, `${selector} final line: ${lastLine.text}`).toBeGreaterThanOrEqual(4)
    }
  })
}

test('adds the bottom safe area to mobile navigation and matching hero clearance', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await stubReadyApp(page)
  await page.goto('/')
  await page.evaluate(() => document.documentElement.style.setProperty('--safe-area-bottom', '24px'))

  const sizes = await page.evaluate(() => {
    const nav = getComputedStyle(document.querySelector('nav')!)
    const hero = getComputedStyle(document.querySelector('.hero-frame')!)
    return { navHeight: nav.height, navPaddingBottom: nav.paddingBottom, heroPaddingBottom: hero.paddingBottom }
  })
  expect(sizes).toEqual({ navHeight: '102px', navPaddingBottom: '34px', heroPaddingBottom: '121px' })
})

test('keeps selected solid-surface text combinations above WCAG AA after rgba composition', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await stubReadyApp(page)
  await page.goto('/')

  const ratios = await page.evaluate((selectors) => {
    type Color = [number, number, number, number]
    const parse = (value: string): Color => {
      const parts = value.match(/[\d.]+/g)?.map(Number) ?? []
      return [parts[0] ?? 0, parts[1] ?? 0, parts[2] ?? 0, parts[3] ?? 1]
    }
    const composite = (front: Color, back: Color): Color => {
      const alpha = front[3] + back[3] * (1 - front[3])
      return [
        (front[0] * front[3] + back[0] * back[3] * (1 - front[3])) / alpha,
        (front[1] * front[3] + back[1] * back[3] * (1 - front[3])) / alpha,
        (front[2] * front[3] + back[2] * back[3] * (1 - front[3])) / alpha,
        alpha,
      ]
    }
    const background = (element: Element): Color => {
      const layers: Color[] = []
      for (let current: Element | null = element; current; current = current.parentElement) {
        const color = parse(getComputedStyle(current).backgroundColor)
        if (color[3] > 0) layers.push(color)
      }
      return layers.reverse().reduce((back, front) => composite(front, back), [0, 0, 0, 1] as Color)
    }
    const luminance = (color: Color) => {
      const channels = color.slice(0, 3).map(value => {
        const normalized = value / 255
        return normalized <= .04045 ? normalized / 12.92 : ((normalized + .055) / 1.055) ** 2.4
      })
      return .2126 * channels[0] + .7152 * channels[1] + .0722 * channels[2]
    }
    return Object.fromEntries(selectors.map(selector => {
      const element = document.querySelector(selector)!
      const foreground = luminance(parse(getComputedStyle(element).color))
      const backdrop = luminance(background(element))
      return [selector, (Math.max(foreground, backdrop) + .05) / (Math.min(foreground, backdrop) + .05)]
    }))
  }, ['.demo-disclosure span', '.oreum-record p', '.privacy', '.primary-action', '.nav-item.active span'])

  for (const ratio of Object.values(ratios)) expect(ratio).toBeGreaterThanOrEqual(4.5)
})
