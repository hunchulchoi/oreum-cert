insert into oreums (
    id, slug, name, region, difficulty, theme, summary, altitude_meters, featured_rank, synthetic
)
select
    md5('oreum-' || n)::uuid,
    'demo-oreum-' || lpad(n::text, 3, '0'),
    case when n <= 10 then
        (array['새별결', '돌담바람', '노을물결', '숨은곶', '동백언덕',
               '바람마루', '억새달', '고요숲', '검은돌', '구름밭'])[n]
    else '가상 오름 ' || lpad(n::text, 3, '0') end,
    (array['제주시 동부', '제주시 서부', '서귀포시 동부', '서귀포시 서부'])[((n - 1) % 4) + 1],
    (array['쉬움', '보통', '도전'])[((n - 1) % 3) + 1],
    (array['숲길', '억새', '노을', '전망'])[((n - 1) % 4) + 1],
    '검증 흐름을 위한 합성 데이터입니다. 실제 탐방 안내로 사용하지 마세요.',
    80 + ((n * 17) % 540),
    case when n <= 10 then n else null end,
    true
from generate_series(1, 100) as n;

insert into verification_points (
    id, oreum_id, label, latitude, longitude, radius_meters, policy_version, active
)
select
    md5('verification-point-' || n)::uuid,
    md5('oreum-' || n)::uuid,
    '가상 인증지점 ' || lpad(n::text, 3, '0'),
    33.250000 + ((n - 1) / 10) * 0.015000,
    126.250000 + ((n - 1) % 10) * 0.025000,
    100,
    1,
    true
from generate_series(1, 100) as n;
