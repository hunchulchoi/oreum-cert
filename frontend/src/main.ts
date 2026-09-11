import { createApp, nextTick, onMounted, ref, watch } from 'vue'
import './style.css'
import './hero-adjust.css'

type Oreum = { id: string; name: string; region: string; difficulty: string; altitudeMeters: number; summary: string }

const App = {
  setup() {
    const oreum = ref<Oreum | null>(null)
    const status = ref('중앙의 목표 지점으로 이동하면 인증할 수 있어요.')
    const busy = ref(false)
    const measured = ref(false)
    const challengeId = ref<string | null>(null)
    const photos = ref<File[]>([])
    const uploadBusy = ref(false)
    const uploadStatus = ref('')
    const locationPermissionDenied = ref(false)
    const permissionCloseButton = ref<HTMLButtonElement | null>(null)
    const locationTrigger = ref<HTMLElement | null>(null)

    watch(locationPermissionDenied, async denied => {
      if (!denied) return
      await nextTick()
      permissionCloseButton.value?.focus()
    })

    onMounted(async () => {
      try {
        const response = await fetch('/api/v1/oreums?size=1')
        const data = await response.json()
        oreum.value = data.items[0]
      } catch {
        status.value = '오름 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.'
      }
    })

    async function measure() {
      if (!oreum.value || busy.value || measured.value) return
      locationTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
      busy.value = true
      locationPermissionDenied.value = false
      status.value = '위치 권한을 확인하는 중입니다.'
      try {
        const challengeResponse = await fetch(`/api/v1/oreums/${oreum.value.id}/location-challenges`, { method: 'POST' })
        if (!challengeResponse.ok) {
          status.value = '위치 인증을 시작하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        const challenge = await challengeResponse.json()
        challengeId.value = challenge.id
        const position = await new Promise<GeolocationPosition>((resolve, reject) =>
          navigator.geolocation
            ? navigator.geolocation.getCurrentPosition(resolve, reject, { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 })
            : reject(new Error('geolocation unavailable'))
        )
        const response = await fetch('/api/v1/location-decisions', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'Idempotency-Key': crypto.randomUUID() },
          body: JSON.stringify({
            nonce: challenge.nonce,
            latitude: position.coords.latitude,
            longitude: position.coords.longitude,
            accuracyMeters: position.coords.accuracy,
            measuredAt: new Date(position.timestamp).toISOString()
          })
        })
        if (!response.ok) {
          status.value = '위치 인증 판정을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        const decision = await response.json()
        if (decision.verdict === 'OUT_OF_RANGE') {
          status.value = '인증 범위를 벗어났습니다. 인증 지점에 가까워진 뒤 다시 시도해 주세요.'
          return
        }
        measured.value = true
        status.value = decision.verdict === 'QUALIFIED'
          ? `인증 기준을 충족했습니다 · 거리 약 ${decision.distanceBucketMeters}m`
          : '자동 인증 대신 검토가 필요합니다. 현장 사진을 첨부해 주세요.'
      } catch (error) {
        const code = typeof error === 'object' && error !== null && 'code' in error
          ? (error as { code?: unknown }).code
          : undefined
        locationPermissionDenied.value = code === 1
        status.value = code === 1
          ? '위치를 가져오지 못했습니다. 브라우저 위치 권한을 허용한 뒤 다시 시도해 주세요.'
          : code === 3
            ? '위치 측정 시간이 초과되었습니다. 신호가 좋은 곳에서 다시 시도해 주세요.'
            : '위치를 가져오지 못했습니다. 잠시 후 다시 시도해 주세요.'
      } finally {
        busy.value = false
      }
    }

    function trapPermissionModalFocus(event: KeyboardEvent) {
      const controls = Array.from((event.currentTarget as HTMLElement).querySelectorAll<HTMLButtonElement>('button:not(:disabled)'))
      const first = controls[0]
      const last = controls[controls.length - 1]
      if (!first || !last) return
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault()
        first.focus()
      }
    }

    async function closePermissionModal() {
      locationPermissionDenied.value = false
      await nextTick()
      locationTrigger.value?.focus()
    }

    function selectPhotos(event: Event) {
      photos.value = Array.from((event.target as HTMLInputElement).files ?? [])
      uploadStatus.value = photos.value.length ? `${photos.value.length}장을 선택했습니다. 첫 번째 사진이 대표 사진입니다.` : ''
    }

    async function submitPhotos() {
      if (uploadBusy.value) return
      if (!oreum.value || !photos.value.length) {
        uploadStatus.value = '대표 사진을 포함해 1~10장을 선택해 주세요.'
        return
      }
      if (photos.value.length > 10) {
        uploadStatus.value = '사진은 최대 10장까지 제출할 수 있습니다.'
        return
      }
      uploadBusy.value = true
      uploadStatus.value = '비공개 보관용 사진을 준비하는 중입니다.'
      try {
        const created = await fetch(`/api/v1/oreums/${oreum.value.id}/verifications`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(challengeId.value ? { locationChallengeId: challengeId.value } : {})
        })
        if (!created.ok) {
          const problem = await created.json().catch(() => null) as { code?: string } | null
          if (created.status === 403 && problem?.code === 'MEMBER_SUSPENDED') throw new Error('member suspended')
          throw new Error('verification creation failed')
        }
        const verification = await created.json()
        const form = new FormData()
        photos.value.forEach(photo => form.append('files', photo))
        form.append('coverIndex', '1')
        const uploaded = await fetch(`/api/v1/verifications/${verification.verificationId}/photos`, { method: 'POST', body: form })
        if (!uploaded.ok) {
          const problem = await uploaded.json().catch(() => null) as { code?: string } | null
          if (uploaded.status === 403 && problem?.code === 'MEMBER_SUSPENDED') throw new Error('member suspended')
          throw new Error('photo upload failed')
        }
        uploadStatus.value = '사진을 비공개로 저장했습니다. 검토 대기 상태로 처리됩니다.'
      } catch (error) {
        uploadStatus.value = error instanceof Error && error.message === 'member suspended'
          ? '현재 계정은 인증과 사진 제출을 할 수 없습니다. 계정 상태를 확인해 주세요.'
          : '사진을 제출하지 못했습니다. 형식·용량을 확인한 뒤 다시 시도해 주세요.'
      } finally {
        uploadBusy.value = false
      }
    }

    return { oreum, status, busy, measured, measure, locationPermissionDenied, permissionCloseButton, trapPermissionModalFocus, closePermissionModal, photos, uploadBusy, uploadStatus, selectPhotos, submitPhotos }
  },
  template: `
    <main class="app">
      <div v-if="locationPermissionDenied" class="permission-modal" role="dialog" aria-modal="true" aria-labelledby="permission-title">
        <div class="permission-modal__backdrop" @click="closePermissionModal"></div>
        <section class="permission-modal__panel" @keydown.esc="closePermissionModal" @keydown.tab="trapPermissionModalFocus">
          <button ref="permissionCloseButton" class="permission-modal__close" type="button" aria-label="안내 닫기" @click="closePermissionModal">×</button>
          <p class="permission-modal__icon" aria-hidden="true">⌾</p><h2 id="permission-title">위치 권한이 필요해요</h2>
          <p>브라우저 주소창의 위치 권한을 허용한 뒤 다시 시도해 주세요. 위치는 인증 판정에만 사용됩니다.</p>
          <button type="button" @click="locationPermissionDenied = false; measure()">다시 시도하기</button>
        </section>
      </div>
      <section class="hero-frame">
        <header class="header">
          <div><strong>OREUM CERT</strong><p>오름을 걷는, 또 하나의 기록</p></div>
          <div class="demo"><b>MVP DEMO</b><span>지금은, 가볍게 경험해보세요.</span></div>
        </header>
        <section class="terrain">
          <aside class="oreum-record">
            <small>선택한 오름</small><h1>{{ oreum?.name || '새별오름' }}</h1><b>해발 {{ oreum?.altitudeMeters || 519 }}m</b>
            <em>{{ oreum?.difficulty || '쉬움' }}</em><p>{{ oreum?.summary || '넓은 능선과 탁 트인 조망이 매력적인 오름' }}</p>
            <hr><dl><div><dt>▲</dt><dd>{{ oreum?.region || '제주특별자치도 애월읍' }}</dd></div><div><dt>●</dt><dd>인증 지점<br>정상 부근</dd></div><div><dt>▤</dt><dd>권장 소요 시간<br>약 1~2시간</dd></div></dl>
          </aside>
          <div class="dial" :class="{ done: measured }" aria-label="GPS 인증 반경 100m">
            <span class="compass north">N</span><span class="compass west">W</span><span class="compass east">E</span><span class="compass south">S</span>
            <div class="outer-ring"></div><div class="inner-ring"></div><div class="mountain">▲<small>{{ oreum?.name || '새별오름' }}<br>{{ oreum?.altitudeMeters || 519 }}m</small></div><div class="target"><i></i><b>{{ measured ? '0m' : '68m' }}</b></div><strong class="radius">100m<small>인증 기준</small></strong>
          </div>
          <button class="position-chip" @click="measure" :disabled="busy || measured || !oreum">⌾ 내 위치</button>
        </section>
        <section class="result" aria-live="polite"><span class="info">i</span><div><b>{{ measured ? '위치 판정 결과' : '현재 인증 지점 근처에 있습니다.' }}</b><p>{{ status }}</p></div><strong>{{ measured ? '완료' : '68m' }}<small>{{ measured ? '' : '목표 지점까지' }}</small></strong></section>
        <section class="steps"><div class="steps-heading"><h2>인증 진행 상황</h2><p>오름 인증은 이렇게 진행돼요.</p></div><div class="step-line"><i></i><i></i></div><article class="active"><b>1</b><span class="step-icon">⌾</span><strong>GPS 위치 확인</strong><em>확인 완료</em></article><article :class="{ active: measured }"><b>2</b><span class="step-icon">▣</span><strong>현장 사진 촬영</strong><em>{{ measured ? '사진을 첨부해요' : '곧 진행돼요' }}</em></article><article><b>3</b><span class="step-icon">▤</span><strong>간단한 한 줄 리뷰</strong><em>곧 진행돼요</em></article></section>
        <button class="primary-action" @click="measure" :disabled="busy || measured || !oreum">{{ busy ? '위치 측정 중…' : measured ? '위치 인증 완료' : '⌾ 인증 지점 확인  →' }}</button>
        <p class="privacy">▣ 이용자의 위치와 촬영한 사진은 오름 인증 목적으로만 사용되며, 안전하게 보호됩니다.</p>
        <nav><b>⌂<span>오름하기</span></b><b>⌑<span>기록하기</span></b><b>△<span>나의 오름</span></b><b>☰<span>더보기</span></b></nav>
      </section>
      <section v-if="measured" class="photo-submit"><label for="photos">현장 사진 <small>JPEG · PNG · WebP / 장당 10MB · 최대 10장</small></label><input id="photos" type="file" accept="image/jpeg,image/png,image/webp" multiple @change="selectPhotos"><p aria-live="polite">{{ uploadStatus || '대표 사진은 첫 번째로 선택한 사진입니다. EXIF 위치 정보는 제거해 비공개 보관합니다.' }}</p><button @click="submitPhotos" :disabled="uploadBusy || !photos.length">{{ uploadBusy ? '사진 제출 중…' : '사진 제출하기' }}</button></section>
    </main>`
}

createApp(App).mount('#app')
