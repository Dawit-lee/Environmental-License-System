-- Rule set v5: gaps found by a second real case (a new incinerator outside an urban area).
-- Article text read on 국가법령정보센터 (law.go.kr) on 2026-11-30 (농지법 시행 2026-09-18, 시행령 시행 2026-09-18).
-- Nothing here comes from a real project's documents.
--   A  도시·군계획시설 결정·실시계획 인가: 도시지역 밖 미결정을 「해당 없음」 대신 확인 필요(review)로 — new rule versions
--   B  농업진흥지역 해제 (new input agri_promotion_area), 농지전용 허가·협의 (land_categories FARMLAND)

INSERT INTO law_catalog (law_id, name, kind, short_name, last_mst, last_promulgated_on, last_enforced_on, source) VALUES
    ('000479', '농지법', 'LAW', NULL, 284301, '2026-03-17', '2026-09-18', 'SEED'),
    ('003263', '농지법 시행령', 'DECREE', NULL, 288811, '2026-08-18', '2026-09-18', 'SEED')
ON CONFLICT (law_id) DO NOTHING;

UPDATE law_catalog c SET parent_id = p.id
FROM law_catalog p
WHERE c.parent_id IS NULL AND p.kind = 'LAW' AND c.name IN (p.name || ' 시행령', p.name || ' 시행규칙');

CREATE OR REPLACE FUNCTION pg_temp.ref(lid TEXT, art TEXT) RETURNS JSONB AS $$
    SELECT jsonb_build_object('law_catalog_id', (SELECT id FROM law_catalog WHERE law_id = lid), 'article_no', art)
$$ LANGUAGE sql;

-- ---- A: rows are immutable: retire v1, insert v2 with the same text and a review branch ----------------------------
UPDATE derivation_rule SET status = 'RETIRED', retired_in_ruleset = 5, retired_at = now()
WHERE status = 'ACTIVE' AND rule_key IN ('URBAN_FACILITY_DECISION', 'URBAN_FACILITY_IMPL_PLAN');

INSERT INTO derivation_rule (rule_key, version, status, facility_types, project_kinds, permit_name, field, category,
                             condition, criterion_text, law_refs, legal_basis_text, approval_stage, required_by, note,
                             source_ref, source_quote, activated_in_ruleset)
SELECT rule_key, 2, 'ACTIVE', facility_types, project_kinds, permit_name, field, category,
       x.condition::jsonb, x.criterion, law_refs, legal_basis_text, approval_stage, required_by, x.note,
       source_ref, source_quote, 5
FROM derivation_rule d
JOIN (VALUES
    ('URBAN_FACILITY_DECISION',
     '{"all":[{"any":[{"field":"zoning","op":"==","value":"URBAN"},'
         || '{"review":"비도시지역 폐기물처리시설의 도시·군계획시설 결정 필요 여부 확인(국토계획법 시행령 §35 ①)"}]},'
         || '{"not":{"field":"urban_facility_decided","op":"is_true"}}]}',
     '도시지역에 설치하고 아직 도시·군계획시설로 결정되지 않은 폐기물처리시설 (도시지역 밖 미결정은 확인 필요)',
     '도시지역 밖은 결정 없이 설치할 수 있는 시설 범위가 다르고(시행령 §35 ① 2호) 해석이 갈린다 — 해당 없음으로 단정하지 않고 '
         || '확인 필요로 낸다. 발전시설 등 함께 설치하는 다른 기반시설의 결정은 따로 확인.'),
    ('URBAN_FACILITY_IMPL_PLAN',
     '{"any":[{"field":"urban_facility_decided","op":"is_true"},{"field":"zoning","op":"==","value":"URBAN"},'
         || '{"review":"비도시지역 폐기물처리시설의 도시·군계획시설 결정 필요 여부 확인(국토계획법 시행령 §35 ①) — 결정하면 실시계획 인가 대상"}]}',
     '도시·군계획시설로 결정된(또는 도시지역이라 결정해야 하는) 시설을 설치하는 사업 (도시지역 밖 미결정은 확인 필요)',
     '시행자가 국토교통부장관·시도지사·대도시 시장이면 인가 없이 작성·고시. 도시지역 밖에서 결정 여부가 정해지지 않았으면 확인 필요.')
) AS x(key, condition, criterion, note) ON x.key = d.rule_key
WHERE d.version = 1;

-- ---- B: 농지법 ----------------------------------------------------------------------------------------------------
INSERT INTO derivation_rule (rule_key, version, status, facility_types, project_kinds, permit_name, field, category,
                             condition, criterion_text, law_refs, legal_basis_text, approval_stage, required_by, note,
                             source_ref, source_quote, activated_in_ruleset)
VALUES
-- 소각시설은 농업진흥구역·보호구역에서 할 수 있는 행위(법 §32, 시행령 §29 ⑥ 공공시설)에 없다 → 부지를 해제해야 한다
('AGRI_PROMOTION_RELEASE', 1, 'ACTIVE', '{INCINERATION}', '{}', '농업진흥지역 해제', '공통', 'SITE',
 '{"field":"agri_promotion_area","op":"is_true"}',
 '부지에 농업진흥지역(농업진흥구역·농업보호구역)이 포함된 경우',
 jsonb_build_array(pg_temp.ref('000479', '제31조'), pg_temp.ref('000479', '제32조'), pg_temp.ref('003263', '제28조'),
                   pg_temp.ref('003263', '제29조')),
 '농지법 §31 ①, §32 ①·②; 시행령 §28 ①·③, §29 ⑥', 'PLANNING',
 '{"gate":"OTHER","offset_days":0,"text":"농지전용 허가·협의 전"}',
 '비워 두면 판정하지 않는다(지목에 농지가 있어도 진흥지역인지는 토지이용계획확인서로 확인). 시·도지사가 해제하며, '
     || '1만㎡ 이하는 농림축산식품부장관 승인 없이 할 수 있다(시행령 §28 ③ 2호 가목, 미리 전용협의를 거친 지역은 면적 제한 없음).',
 '농지법 제31조·제32조, 시행령 제28조·제29조 (law.go.kr)',
 '시ㆍ도지사는 대통령령으로 정하는 사유가 있으면 농업진흥지역 또는 용도구역을 변경하거나 해제할 수 있다. / '
     || '법 제34조제2항제1호에 해당하는 경우로서 미리 농지의 전용에 관한 협의를 하는 경우', 5),

('FARMLAND_CONVERSION', 1, 'ACTIVE', '{}', '{}', '농지전용 허가·협의', '공통', 'SITE',
 '{"field":"land_categories","op":"contains_any","value":["FARMLAND"]}',
 '부지 지목에 전·답·과수원이 있는 경우',
 jsonb_build_array(pg_temp.ref('000479', '제34조'), pg_temp.ref('003263', '제32조')),
 '농지법 §34 ①·②', 'PLANNING',
 '{"gate":"OTHER","offset_days":0,"text":"도시·군계획시설 결정 또는 개발행위·건축허가 전"}',
 '도시지역에 도시·군계획시설을 결정하면서 농지가 포함되면 결정권자가 미리 협의(§34 ② 1호), 그 밖에는 사업자가 허가(§34 ①). '
     || '협의를 거친 도시지역·계획관리지역 농지는 따로 허가받지 않는다(§34 ① 2호). 다른 법률로 의제되는 협의를 포함. 농지보전부담금 별도.',
 '농지법 제34조, 시행령 제32조 (law.go.kr)',
 '농지를 전용하려는 자는 … 농림축산식품부장관의 허가(다른 법률에 따라 농지전용허가가 의제되는 협의를 포함한다. 이하 같다)를 받아야 한다. / '
     || '도시지역에 도시ㆍ군계획시설을 결정할 때에 해당 지역 예정지 또는 시설 예정지에 농지가 포함되어 있는 경우', 5);

UPDATE ruleset_state SET version = 5;
