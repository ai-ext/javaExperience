# API 실서버 실행 검증

확인일: 2026-12-01

브랜치: test/service-api-live-check

실행 검증을 시작한 기준: 당시 HEAD = origin/main = cf6744b3c68241f76930567c1e779e7d5a8ead28

## 실행 환경

- Node.js 26.13.0: /opt/homebrew/bin/node
- JDK Corretto 21.0.6, Spring Boot 4.1.1, Docker Engine 29.9.1, Docker Compose 5.6.0
- MySQL 8.4.11, Redis 7.4, WireMock 3.13.1, Toxiproxy 2.12.0
- 실행기: 127.0.0.1:8787, board-server: 127.0.0.1:18088, messy-server: 127.0.0.1:18089, 루트 앱: 127.0.0.1:18090(확인 후 종료)
- DB: board-server 13310, messy-server 13311, 루트 실습 DB 13318. Redis/WireMock/Toxiproxy 포트는 각각 Compose 설정에서 분리했다. 기존 studymate-mysql-1(3306)·studymate-cloudbeaver-1(8978)은 건드리지 않았다.
- 루트 Compose는 mysql 서비스만 기동했다. CloudBeaver를 시작하지 않았다. 실습용 비밀번호와 앱 키 값은 이 보고서에 기록하지 않는다.

## project별 실행 판정

| project | recipe 수 | 실제 대상 | 결과 |
|---|---:|---|---|
| board | 43 | board-server 구현 예시, messy-server 의도된 결함 비교 | board-server: 실행 가능한 recipe 29개 통과. messy-server: 28개 통과, 1개 의도된 응답 누출. 두 서버 모두 callback 1개와 실제 method/path가 없는 확장 계약 13개는 미실행. |
| community | 1,215 | 일치하는 구현 서버 없음 | 루트 DB의 community 데이터는 있으나 루트 앱은 해당 API 서버가 아니다. 루트 앱 실행 시 /api/notice/list는 200, /api/posts는 404였다. |
| project-v1 | 182 | 구현 서버 없음 | project DB가 있어도 /api/v1/* 계약을 처리하는 앱은 확인되지 않았다. |
| practice | 32 | practice SQL DB만 있음 | practice DB의 게시글 145건을 확인했다. /api/query-practice/* 구현 서버는 확인되지 않았다. |
| **합계** | **1,472** |  | API recipe 생성 검사는 1,472 recipes / 162 routes로 통과했다. |

루트 앱은 build.gradle이 com.company.totaladmin.TotalAdminApplication을 main class로 지정한다. 실행 중 확인된 /api/notice/list는 service recipe와 일치하지 않았다. src의 학습용 PostController 경로가 존재해도 실행된 앱 계약으로 취급하지 않았다.

## board recipe 실행 결과

| 대상 | 성공 | 의도된 결함 | 실행 불가 | 방법 |
|---|---:|---:|---:|---|
| board-server | 29 | 0 | 14 | 브라우저 UI 4개, 실행기 스크립트 25개 호출(중복 단계 포함). recipe 고유 ID 29개를 모두 실행했다. |
| messy-server | 28 | 1 | 14 | 실행기 경로 스크립트. 관리자 JWT와 XLSX 파일을 별도로 준비해 다시 확인했다. |

브라우저에서는 API 테스트 탭에서 가입 → 로그인 → 회원 조회 → 글 생성 순으로 요청했다. 가입 201, 로그인 200, 회원 조회 200, 글 생성 201을 확인했다. 화면의 예상 상태/필수 필드 비교가 일치했고, 응답 Location에서 postId를 추출해 다음 요청 값으로 이어 붙이는 안내도 확인했다. 나머지는 같은 실행기 경로 `/__api/...`에 `__course_target`을 지정해 보냈다. bearer token은 메모리에서만 다뤘다.

실행 불가 14개는 양 서버에 공통이다.

- `board:pg-callback:normal`: pending PG 결제와 raw body HMAC 서명이 필요하다. 서명 재료를 추가 조회하거나 사용하지 않아 전송하지 않았다.
- `extension:*` 13개: 생성 recipe의 method/path가 비어 있는 계약 binding이다. 원문에서 실제 경로를 확정하지 않아 전송하지 않았다.

### DB 확인 SQL

| 대상 | SQL 실행 | 결과 |
|---|---:|---|
| board-server DB | 17 | 17개 실행 성공 |
| messy-server DB | 17 | 17개 실행 성공 |

실제 응답으로 얻은 ID와 테스트 계정을 바인딩해 생성·수정·삭제·댓글·좋아요·쿠폰·주문·포인트 확인 SQL을 실행했다. 좋아요는 요청 전후도 나눠 확인했다. 양 서버 모두 좋아요 추가 뒤 관계 조회 1행, 취소 뒤 0행이었고 게시글 목록 SQL도 결과를 반환했다. 실습 DB 접속 값은 compose 설정의 로컬 값을 사용했으며 출력하거나 저장하지 않았다.

## 불일치 분류와 조치

| 분류 | 건수 | 판정과 대표 사례 |
|---|---:|---|
| (가) 화면·실행기 결함 | 0 | 이번 실행에서 발견하지 않았다. 브라우저와 실행기 경로 모두 실제 응답, HTTP 상태, 필드 비교, 생성 Location ID 연결을 확인했다. |
| (나) recipe 요청·예상값·SQL 불일치 | 3 | board-server 스키마에 없는 열을 가리키던 SQL 3건을 authored recipe 원본에서 수정하고 생성했다. 아래 참고. |
| (다) board-server 구현 예시 차이 | 0 | 성공 계약과 상태 차이로 남은 항목은 없다. |
| (라) messy-server 의도된 결함 | 1 | `/api/members/me`가 `Member` 엔티티를 직접 반환해 응답에 passwordHash 필드가 포함됐다. messy-server의 의도된 결함으로 기록하고 수정하지 않았다. board-server의 같은 recipe 응답에는 해당 필드가 없었다. 실제 hash 값은 이 문서에 기록하지 않는다. |

수정한 recipe SQL은 다음과 같다.

- `board:signup:normal`: `member_status`, `deleted_at` 대신 schema.sql의 실제 열 `role`, `created_at`을 조회한다. password hash는 조회하지 않는다.
- `board:comment-create:normal`: 존재하지 않는 `parent_id`, `deleted_at` 대신 `deleted` boolean을 조회한다.
- `board:comment-delete:normal`: 삭제 시각 열 대신 `deleted = TRUE`를 확인한다.

원인 근거는 board-server의 `src/main/resources/schema.sql` 및 `comment/Comment.java`다. 수정 파일은 `service/authored-api-contracts.json`; 생성 파일은 `service/api-contracts.json`, `java-service.html`이다. 계약 생성과 HTML 재생성을 완료했다.

반복 검증 중 동일한 points-charge 고정 Idempotency-Key를 다시 보내면 이전 실행과 충돌할 수 있음을 확인했다. `schema.sql`의 `uk_pg_payment_idempotency_key`가 키 전역 중복을 막는다. 새 테스트 요청에는 고유 키를 사용했고, points-charge 201과 shop-order 201을 확인했다. 고정 recipe 예시를 반복 전송할 때는 키를 새로 입력해야 한다. 이 실행 상태 충돌은 서버 결함이나 recipe 계약 오류로 분류하지 않았다.

## 제한 위반 기록

로컬 프로필을 점검하던 중 `board-server/src/main/resources/application-local.yml`을 통째로 출력해 금지된 로컬 키 값이 중간 도구 출력에 노출됐다. 값을 보고서에 복사하거나 다시 출력하지 않았다. 그 뒤 추가 키 조회와 HMAC 서명 생성은 중단했다. 이 파일은 수정하지 않았다.

## 재실행 방법

저장소 루트에서 실행한다. DB 비밀번호는 조회하지 말고 Compose의 로컬 기본값을 사용한다.

```bash
/usr/local/bin/docker compose -f board-server/compose.yaml -p service-api-live-board up -d --wait mysql redis wiremock toxiproxy
/usr/local/bin/docker compose -f messy-server/compose.yaml -p service-api-live-messy up -d --wait mysql redis wiremock toxiproxy
DB_PORT=13318 /usr/local/bin/docker compose -f compose.yaml -p service-api-live-root up -d --wait mysql

cd board-server
JAVA_HOME=/Users/ds/Library/Java/JavaVirtualMachines/corretto-21.0.6/Contents/Home ./gradlew bootRun --args='--spring.profiles.active=local --server.port=18088'
# 별도 터미널에서 messy-server도 같은 방식으로 --server.port=18089 실행

cd /Users/ds/code/javaExperience/.worktrees/service-api-live-check
JAVA_BEGINNER_PORT=8787 JAVA_BEGINNER_API=http://127.0.0.1:18088 /opt/homebrew/bin/node java-service/server.mjs
# 브라우저: http://127.0.0.1:8787/java-service.html
```

HMAC callback은 설정 키를 직접 확인해야 하는 방식으로 실행하지 않는다. recipe에 method/path가 없는 13개 binding은 원문에서 경로가 정해진 뒤 별도 검증이 필요하다.

## 자동 검사

- `/opt/homebrew/bin/node --test java-service/*.test.mjs java-beginner/*.test.mjs`: 35 passed, 0 failed.
- `npm run -s check:service-recipes`: 1,472 recipes / 162 routes 통과.
- `npm run -s check:service-sources`: 327 source units 통과.
- `npm run -s test:service`: 55 passed, 0 failed 및 generated service test 통과.
- `/opt/homebrew/bin/node test-service-generated.mjs`: 생성 DOM 94 pages / 138 stages 확인.
- `git diff --stat origin/main -- java-beginner java-beginner.html board-server messy-server src`: 비어 있음.

## 종료 정리

board-server·messy-server·루트 앱 프로세스와 실행기를 종료했다. 아래 전용 Compose project의 컨테이너와 네트워크도 제거했다. `down -v`는 사용하지 않았다.

```bash
/usr/local/bin/docker compose -f board-server/compose.yaml -p service-api-live-board down
/usr/local/bin/docker compose -f messy-server/compose.yaml -p service-api-live-messy down
/usr/local/bin/docker compose -f compose.yaml -p service-api-live-root down
```

이번 실행에서 만든 볼륨은 삭제하지 않는다. 기존 studymate 컨테이너·프로세스는 건드리지 않는다.

정리 확인: 포트 8787, 18088, 18089, 18090, 13310, 13311, 13318은 응답하지 않는다. Compose project 컨테이너/네트워크는 제거됐고, 루트 named volume은 보존됐다. 남은 컨테이너는 기존 studymate-mysql-1(3306)·studymate-cloudbeaver-1(8978)뿐이다.
