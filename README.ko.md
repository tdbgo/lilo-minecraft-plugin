# LILO

LILO by PLAYCITY BLOCK · [English documentation](README.md)

LILO는 마인크래프트 서버의 실시간 플레이어 위치와 세션 이벤트를 운영자가 지정한
HTTP 엔드포인트로 전송하는 서버 사이드 Paper 플러그인입니다. LILO는 일정 주기마다
추적 대상 플레이어의 위치를 수집해 JSON으로 전송합니다. 플레이어가 접속하면 접속
이벤트를, 퇴장하거나 추적 대상에서 제외되면 오프라인 알림을 보냅니다.

LILO는 데이터를 만들어 보내는 역할만 합니다. 데이터를 저장하지 않고, 화면에
표시하지 않으며, 누가 열람할 수 있는지도 제어하지 않습니다. 수신 서비스는
운영자의 것입니다. URL을 정하는 주체도, 그 뒤의 서버를 운영하는 주체도, 데이터의
저장·보안·보존 정책을 정하는 주체도 모두 운영자입니다.

LILO는 실제 운영 서버에서 직접 구현하기 번거로운 부분을 처리합니다. 전송
직전마다 플레이어별로 가장 최신의 대기 중 위치만 남겨 중복 대기 작업을 줄이고,
배치 크기에도 상한이 있습니다. HTTP 작업은 메인 서버 스레드 밖에서 실행됩니다.
재시도 대상인 접속·오프라인 요청은 지수적으로 간격을 늘려 재시도하지만 주기적
위치 푸시는 재시도하지 않으며, 서킷 브레이커가 응답하지 않는 엔드포인트로의 반복
요청을 차단합니다. 인증은 요청 헤더로 전달되는 공유 시크릿을 사용하며, 원격 호스트로의
평문 HTTP는 명시적으로 허용하지 않는 한 거부됩니다.

주요 활용처는 실시간 지도, 활동 대시보드, 세션 기록입니다. 클라이언트 모드가
필요 없고, 다른 플러그인도 필요 없으며, 런타임에 무언가를 내려받지 않고,
데이터베이스에 직접 연결하지도 않습니다.

## 요구 사항

| 항목 | 요구 사항 |
|---|---|
| 서버 | Paper 26.2 또는 26.3 |
| 자바 | 25 |
| 수신 서비스 | [네트워크 동작](#네트워크-동작)에 설명된 요청을 처리하는, 운영자가 직접 운영하는 HTTP 또는 HTTPS 엔드포인트 |
| 클라이언트 모드 | 필요 없음 |
| 다른 플러그인 | 필요 없음 |
| 공유 시크릿 | 32자 이상 |

LILO는 `paper-api` 26.3 빌드 273을 대상으로 빌드되며 `api-version: '26.2'`를 선언합니다.
자바 25로 컴파일되고, 빌드가 자바 25 툴체인을 강제합니다. 그 외의 플랫폼이나
버전에 대해서는 어떠한 호환성도 주장하지 않습니다.

## 설치

1. 아래 래퍼 명령으로 `lilo-plugin-2.5.0.jar`를 빌드합니다. 게시된 버전은 [GitHub Releases](https://github.com/tdbgo/lilo-minecraft-plugin/releases)에서 확인할 수 있습니다.
2. 서버를 정지합니다.
3. JAR 파일을 서버의 `plugins` 디렉터리에 복사합니다.
4. 서버를 시작합니다. 첫 시작 시 `plugins/LILO/config.yml`이 생성됩니다.
5. 수신 서비스를 설정한 뒤(다음 항목) 리로드하거나 재시작합니다.

소스에서 빌드하려면 저장소 루트에서 래퍼를 실행합니다.

```powershell
.\mvnw.cmd clean package
```

```bash
./mvnw clean package
```

빌드 결과물은 `target/lilo-plugin-2.5.0.jar`에 생성됩니다.

## 빠른 시작

5분이면 충분합니다.

**1. 한 번 시작해 설정 파일을 생성합니다.**

첫 시작 후 `plugins/LILO/config.yml`이 만들어집니다. LILO는 자리표시자 시크릿을
기본값으로 포함하므로, 이 단계에서는 설정 오류를 기록하고 추적을 시작하지
않습니다. 정상적인 동작입니다.

```
LILO configuration error: api secret is missing or still uses the placeholder value
LILO HTTP client was not started; fix config.yml and run /lilo reload
```

**2. 시크릿을 설정합니다.**

32자 이상의 시크릿을 생성합니다. 설정 파일에 시크릿을 남기지 않는 환경 변수
방식을 권장합니다.

```bash
export LILO_SECRET_KEY="your-32-character-or-longer-secret"
```

환경 변수는 **서버가 시작되기 전에** 서버 프로세스의 환경에 설정해야 합니다.
서버가 실행 중일 때는 프로세스 환경이 바뀌지 않습니다. 변수 이름은
`api.secret-env`에서 가져옵니다(기본값 `LILO_SECRET_KEY`). 이 변수가 설정되어
있고 비어 있지 않으면 설정 파일의 `api.secret-key`보다 우선합니다. 그렇지 않으면
`api.secret-key` 값을 사용합니다.

**3. 수신 서비스를 지정합니다.**

```yaml
api:
  url: "https://maps.example.com/api/lilo"

server:
  name: "survival"

players:
  tracked-worlds:
    - world
    - world_nether
    - world_the_end
```

루프백이 아닌 호스트에는 `https`를 사용하세요. 원격 호스트로의 평문 `http`는
`api.allow-insecure-http: true`를 설정하지 않는 한 거부됩니다.

**4. 적용하고 확인합니다.**

```
/lilo reload
/lilo status
/lilo test
```

`/lilo status`는 설정이 유효하고 추적이 `ENABLED` 상태임을 표시해야 합니다.
`/lilo test`는 엔드포인트로 `GET` 요청을 한 번 보내고 HTTP 상태를 보고합니다.

**5. 데이터 수신을 확인합니다.**

플레이어를 이동시킨 뒤, 수신 서비스가 `/players/push`로 `POST` 요청을 받고 있는지
확인합니다. 게임 안에서는 `/lilopos`로 본인 위치를 간단히 점검할 수 있습니다.

## 기본 사용

설정이 끝나면 LILO는 스스로 동작합니다. 무엇을 언제 보내는지 이해하면 설정을
조정하기 쉬워집니다.

**추적 루프.** 반복 서버 작업이 `tracking.update-interval` 틱마다 실행됩니다(기본
`20`, 즉 1초). 매번 접속 중인 플레이어를 순회하며 대상이 아닌 플레이어를
걸러내고, 나머지의 위치 스냅숏을 만듭니다. 스냅숏은 큐에 쌓이고, 전송 직전마다
플레이어별로 가장 최신의 대기 중 위치만 남긴 뒤 최대 `tracking.batch-size`명
단위로 묶여 전송됩니다.

**추적 대상 조건.** 다음 조건을 모두 만족하는 플레이어만 추적됩니다.

- 플레이어의 월드가 `players.tracked-worlds`와 일치합니다(빈 목록은 모든 월드를
  의미합니다).
- `players.require-track-permission`이 `true`(기본값)이면 플레이어가
  `players.track-permission` 권한을 가지고 있습니다(기본값 `lilo.track`, 기본적으로
  모든 플레이어에게 부여).
- 플레이어가 `players.bypass-permission` 권한을 **가지고 있지 않습니다**(기본값
  `lilo.bypass`, 기본적으로 아무에게도 부여되지 않음).
- 플레이어가 `players.exclude-permissions`의 권한을 하나도 가지고 있지 않습니다.
- 플레이어의 게임 모드가 `players.hidden-gamemodes`에 없습니다.
- 플레이어가 접속 중이고, 투명 상태가 아니며, `vanished` 메타데이터 키를 가지고
  있지 않습니다.

기본 설정에서는 추적 대상 월드에 있는 모든 접속 플레이어가 추적되며, 특정
플레이어를 제외하려면 그 플레이어에게 `lilo.bypass`를 부여합니다.

**이동 필터.** `tracking.send-stationary`는 기본값이 `true`이므로 이동 여부와
관계없이 주기마다 스냅숏을 보냅니다. `false`로 바꾸면 마지막으로 확인된 위치에서
`tracking.min-movement` 블록 이상 이동했을 때만 전송합니다. 가만히 있는
플레이어의 트래픽을 줄일 수 있습니다.

**이벤트.** 주기적 스냅숏 외에 LILO가 보내는 것들입니다.

| 상황 | 전송 내용 |
|---|---|
| 플레이어 접속 | `event: "join"`이 포함된 위치 |
| 플레이어 퇴장 | 사유 `disconnect`의 오프라인 요청 |
| 플레이어가 추적 대상에서 제외됨 | 사유 `tracking_excluded`의 오프라인 요청 |
| `/lilo pause` | 사유 `tracking_paused`의 오프라인 요청 |
| 서버 종료 | 사유 `server_shutdown`의 오프라인 요청 |
| `/lilo reload`로 추적이 비활성화됨 | 사유 `tracking_disabled`의 오프라인 요청 |
| `/lilo reload`로 수신 대상이 바뀜 | 사유 `receiver_changed`의 오프라인 요청, 이전 수신 대상으로 전송 |

월드를 이동하거나 100블록을 초과해 텔레포트하면 이동 필터와 무관하게 다음 주기에
위치를 새로 보냅니다.

## 명령어와 권한

모든 `/lilo` 하위 명령은 `lilo.admin` 권한이 필요합니다. 하위 명령은 탭 완성을
지원합니다.

| 명령어 | 설명 | 권한 |
|---|---|---|
| `/lilo` | 명령어 목록 표시 | `lilo.admin` |
| `/lilo reload` | `config.yml`을 다시 읽고 검증한 뒤 HTTP 클라이언트를 재생성 | `lilo.admin` |
| `/lilo status` | 추적 상태, 설정 유효성, 월드 선택자, HTTP 진단 정보 표시 | `lilo.admin` |
| `/lilo pause` | 추적 루프를 중단하고 추적 중이던 플레이어를 오프라인 처리 | `lilo.admin` |
| `/lilo resume` | 설정이 유효하면 추적 루프를 재시작 | `lilo.admin` |
| `/lilo test` | 수신 서비스로 요청을 한 번 보내고 결과를 보고 | `lilo.admin` |
| `/lilopos` | 본인의 좌표와 월드를 표시 | `lilo.pos` |

| 권한 | 기본값 | 효과 |
|---|---|---|
| `lilo.admin` | op | `/lilo`와 모든 하위 명령 사용 |
| `lilo.pos` | 전체 허용 | `/lilopos` 사용 |
| `lilo.track` | 전체 허용 | `players.require-track-permission`이 `true`일 때 추적을 허용 |
| `lilo.bypass` | 전체 거부 | 플레이어를 추적 대상에서 제외 |

`/lilo status`는 API URL, 서버 이름, 갱신 주기, 설정 유효성(유효하지 않으면 개별
오류 내용), 추적 가능 인원과 실제 추적 중인 인원, 월드 선택자와 별칭 개수, HTTP 큐
적재량, 전송·실패·폐기·건너뜀 카운터, 서킷 브레이커 상태, 마지막 응답 코드와 오류
메시지를 보고합니다.

## 설정

설정 파일은 `plugins/LILO/config.yml`입니다. 수정한 뒤에는 `/lilo reload`를
실행하세요.

### api

| 키 | 기본값 | 의미 |
|---|---|---|
| `api.url` | `http://localhost:3000/api/lilo` | 수신 서비스의 기본 URL. 끝의 슬래시는 제거됩니다. |
| `api.secret-key` | `your-secret-key-here` | 환경 변수가 없을 때 사용하는 공유 시크릿. 자리표시자 값은 거부됩니다. |
| `api.secret-env` | `LILO_SECRET_KEY` | 시크릿을 먼저 확인하는 환경 변수 이름. |
| `api.include-secret-in-body` | `false` | 시크릿을 JSON 본문에도 포함. 레거시 수신 측 전용이며, 활성화하면 경고를 기록합니다. |
| `api.allow-insecure-http` | `false` | 루프백이 아닌 호스트에 평문 HTTP를 허용. |
| `api.timeout` | `5000` | 연결 및 읽기 제한 시간(밀리초). 100~120000으로 제한됩니다. |

URL이 호스트를 포함한 유효한 `http`/`https` URI가 아니거나, 시크릿이 비어 있거나
자리표시자 그대로이거나 32자 미만이거나, `server.name`이 비어 있으면 설정이
거부되고 HTTP 클라이언트가 생성되지 않습니다.

### tracking

| 키 | 기본값 | 의미 |
|---|---|---|
| `tracking.enabled` | `true` | 추적 루프의 전체 스위치. |
| `tracking.update-interval` | `20` | 주기(틱). 20틱이 1초입니다. 최솟값 1. |
| `tracking.batch-size` | `100` | 푸시 요청 하나에 담기는 최대 인원. 최솟값 1. |
| `tracking.send-stationary` | `true` | 이동하지 않아도 업데이트를 전송. |
| `tracking.min-movement` | `1.0` | `send-stationary`가 `false`일 때 전송에 필요한 이동 거리(블록). |

### payload

| 키 | 기본값 | 의미 |
|---|---|---|
| `payload.position-decimals` | `2` | X/Y/Z 반올림 자릿수. -1~6으로 제한되며 `-1`은 반올림 비활성화. |
| `payload.rotation-decimals` | `1` | yaw/pitch 반올림 자릿수. -1~6으로 제한되며 `-1`은 반올림 비활성화. |
| `payload.include-rotation` | `true` | `yaw`와 `pitch` 추가. |
| `payload.include-dimension` | `false` | `dimension` 추가(`overworld`, `nether`, `end`). |
| `payload.include-gamemode` | `true` | `gamemode` 추가. |
| `payload.include-health` | `false` | `health`를 정수로 추가. |
| `payload.include-metadata` | `false` | `food`, `level`, `flying`을 담은 `metadata` 추가. |
| `payload.include-server-name` | `false` | 각 플레이어 항목에 `serverName` 추가. |
| `payload.include-world-key` | `false` | 레거시 `world` 필드와 함께 정규 `worldKey` 추가. |

### server와 players

| 키 | 기본값 | 의미 |
|---|---|---|
| `server.name` | `survival` | 푸시 및 오프라인 페이로드 봉투에 포함되는 서버 식별자. 비워 둘 수 없습니다. |
| `players.tracked-worlds` | `world`, `world_nether`, `world_the_end` | 추적할 월드. 레거시 이름과 `minecraft:overworld` 같은 정규 키를 모두 허용합니다. 빈 목록은 모든 월드를 의미합니다. |
| `players.world-aliases` | `{}` | 정규 키를 페이로드에 사용할 레거시 월드 이름으로 매핑. 예: `playcity:city: city_legacy`. |
| `players.require-track-permission` | `true` | 추적 권한을 요구. |
| `players.track-permission` | `lilo.track` | 추적을 허용하는 권한. |
| `players.bypass-permission` | `lilo.bypass` | 플레이어를 제외하는 권한. |
| `players.exclude-permissions` | `[]` | 이 중 하나라도 가지면 제외. |
| `players.hidden-gamemodes` | `[]` | 제외할 게임 모드. 예: `SPECTATOR`. |

바닐라 월드 세 개는 기본 매핑을 가집니다. `minecraft:overworld` → `world`,
`minecraft:the_nether` → `world_nether`, `minecraft:the_end` → `world_the_end`.
`tracked-worlds` 값이 잘못된 형식이면 모든 월드로 확장되지 않고 어떤 월드와도
일치하지 않습니다.

### performance

| 키 | 기본값 | 의미 |
|---|---|---|
| `performance.thread-pool-size` | `2` | HTTP 작업 스레드 수. |
| `performance.max-queued-requests` | `256` | 큐 용량. 초과 요청은 폐기되며 경고가 제한된 빈도로 기록됩니다. |
| `performance.max-retries` | `3` | 재시도 대상 요청의 재시도 횟수. |
| `performance.retry-delay` | `1000` | 기본 재시도 지연(밀리초). |
| `performance.retry-max-delay` | `30000` | 재시도 지연의 상한(밀리초). `retry-delay`보다 낮아지지 않으며, 300000을 넘는 값은 `retry-delay`가 그보다 크지 않은 한 300000으로 낮아집니다. |
| `performance.retry-jitter` | `0.25` | 재시도 지연에 더해지는 무작위 비율. 0.0~1.0으로 제한됩니다. |
| `performance.circuit-breaker-failures` | `5` | 서킷 브레이커를 여는 연속 일시적 실패 횟수. |
| `performance.circuit-breaker-open-ms` | `10000` | 브레이커가 열린 상태로 유지되는 시간. 1000~300000으로 제한됩니다. |

### logging과 messages

`logging.debug`, `logging.log-success`, `logging.log-failures`가 콘솔 출력을
제어합니다. 기본적으로 실패 로그만 켜져 있으며, `debug`를 켜지 않는 한 반복되는
실패는 10초당 한 줄로 제한됩니다.

`messages` 섹션은 `&` 색상 코드를 사용하는 채팅 문자열을 담습니다. 키는 `prefix`,
`reload-success`, `reload-error`, `status-enabled`, `status-disabled`,
`status-players`, `pause-success`, `resume-success`, `resume-error`,
`position-info`, `no-permission`입니다. `position-info`는 X, Y, Z용 `%.1f`
자리표시자 세 개와 `%world%`를 사용하며, 형식이 잘못되면 내장 문구로
대체됩니다.

## 저장

LILO 설정은 `plugins/LILO/config.yml`에 저장합니다. LILO는 서버 공용 bStats 설정도 사용합니다. 시작 시 누락된
기본 키를 추가할 때 이 파일을 다시 씁니다.

나머지는 모두 메모리에만 존재합니다. 마지막 위치, 활성 추적 상태, 일시 정지
상태는 재시작 시 사라지고, HTTP 큐도 디스크에 보존되지 않습니다. LILO는 어떤
형태로도 데이터베이스에 연결하지 않으며, 운영자가 켠 콘솔 로그 외에는 플레이어
데이터의 이력이나 기록을 남기지 않습니다.

## 네트워크 동작

플레이어 위치와 접속·퇴장 이벤트는 운영자가 지정한 `api.url`로 전송합니다.

### 사용 통계 (bStats)

LILO는 공식 bStats 프로젝트 `playcity-lilo`(ID `35855`)에 표준 통계를 보고합니다.
[공식 대시보드](https://bstats.org/plugin/bukkit/playcity-lilo/35855)에서 참여 서버 수, 동시 접속자 수,
LILO·Minecraft 버전 분포를 확인할 수 있습니다. 동시 접속자는 참여 서버에 접속 중인
전체 인원입니다. 개별 서버 이름이나 주소는 공개 통계에 표시되지 않습니다.
bStats에는 표준 통계만 제공하며 플레이어 식별자·좌표·지도 API 인증 정보는 보내지 않습니다.

서버 전체에서 수집을 끄려면 `plugins/bStats/config.yml`의 `enabled`를 `false`로
설정하고 Paper를 재시작하세요. `/lilo status`에서 적용 상태를 확인할 수 있습니다.
배포 담당자를 위한 [bStats 프로젝트 안내](docs/BSTATS.md)도 제공합니다.

### 요청

| 용도 | 메서드 | 경로 | 재시도 |
|---|---|---|---|
| 위치 배치 | POST | `{api.url}/players/push` | 아니요 |
| 접속 이벤트 | POST | `{api.url}/players/push` | 예 |
| 플레이어 오프라인 | POST | `{api.url}/players/{uuid}/offline` | 예 |
| `/lilo test` | GET | `{api.url}/players/current` | 아니요 |

위치 수신 서비스로 보내는 요청에는 다음 헤더를 포함합니다.

```
Content-Type: application/json; charset=utf-8
Accept: application/json
User-Agent: LILO/2.5.0
X-Secret-Key: <시크릿>
```

리다이렉트는 따라가지 않으며 응답은 캐시하지 않습니다.

### 인증

공유 시크릿은 `X-Secret-Key` 요청 헤더로 전송됩니다. 기본적으로 JSON 본문에는
**중복해서 넣지 않습니다.** 본문의 `secretKey` 필드는
`api.include-secret-in-body`를 `true`로 설정하지 않는 한 null입니다. 이 옵션은
레거시 수신 측을 위한 것이며, 켜져 있는 동안 경고를 기록합니다.

루프백이 아닌 호스트로의 평문 HTTP는 기본적으로 거부됩니다. 루프백으로 인정되는
것은 `localhost`, `127.x.x.x`, `::1`뿐입니다. 그 외의 대상에 평문 HTTP를 보내려면
`api.allow-insecure-http: true`를 직접 설정해야 합니다.

### 전송되는 데이터

푸시 요청은 `schemaVersion`(2), 무작위 `requestId`, `sentAt`, `secretKey`(기본값
null), `serverName`, `players` 배열로 이루어진 JSON 봉투입니다. 오프라인 요청은
`schemaVersion`, `requestId`, `secretKey`, `serverName`, `uuid`,
`disconnectReason`, `timestamp`, `sequence`를 포함합니다. `/lilo test` 요청은
본문이 없는 `GET`이므로 봉투도 `server.name`도 담기지 않습니다.

각 플레이어 항목에 담길 수 있는 값입니다.

| 필드 | 전송 조건 | 내용 |
|---|---|---|
| `uuid` | 항상 | 플레이어 UUID |
| `username` | 항상 | 플레이어 이름 |
| `world` | 항상 | 레거시 월드 이름 |
| `x`, `y`, `z` | 항상 | `payload.position-decimals`로 반올림된 좌표 |
| `timestamp` | 항상 | 서버 시각(밀리초) |
| `sequence` | 항상 | 단조 증가 순서 번호 |
| `mode` | 관전 중일 때 | `spectator` |
| `event` | 접속 시 | `join` |
| `worldKey` | `payload.include-world-key` | 정규 월드 키 |
| `yaw`, `pitch` | `payload.include-rotation` | 시선 회전값 |
| `serverName` | `payload.include-server-name` | `server.name` 값 |
| `dimension` | `payload.include-dimension` | `overworld`, `nether`, `end` |
| `gamemode` | `payload.include-gamemode` | 소문자 게임 모드 이름 |
| `health` | `payload.include-health` | 정수형 체력 |
| `metadata` | `payload.include-metadata` | `food`, `level`, `flying` |

꺼져 있는 선택 필드는 0이나 null로 전송되지 않고 JSON에서 아예 빠집니다.
플레이어 UUID, 이름, 좌표는 실제 계정과 실제 게임 내 활동을 식별하므로, 수신
서비스를 개인 데이터를 보관하는 시스템으로 취급하세요. 추적을 켜기 전에 접근을
제한하고 보존 정책을 정해야 합니다.

### 전송, 재시도, 실패 처리

HTTP 작업은 `performance.thread-pool-size`개의 데몬 스레드에서 실행되며, 메인 서버
스레드에서는 절대 실행되지 않습니다. 전송 직전마다 플레이어별로 가장 최신의 대기
중 위치만 남겨 중복 대기 작업을 줄입니다.

재시도 대상 요청(접속 이벤트와 오프라인 알림)은 연결 오류와 HTTP 408, 425, 429,
5xx에 대해 `performance.max-retries`회까지 재시도합니다. 지연은 시도마다 두 배로
늘고, `performance.retry-max-delay`로 상한이 정해지며, `performance.retry-jitter`
비율만큼의 무작위 지연이 더해집니다. 숫자 형식의 `Retry-After` 응답 헤더는 최대
300초까지 해석하며, 최종적으로 예약되는 지연은 그 값과 무관하게
`performance.retry-max-delay`로 다시 제한됩니다. 400, 401, 403, 404 등은
재시도하지 않습니다.

연속된 일시적 실패가 `performance.circuit-breaker-failures`회에 도달하면 브레이커가
`performance.circuit-breaker-open-ms` 동안 열립니다. 열려 있는 동안 주기적 위치
푸시는 건너뛰지만 접속 이벤트, 오프라인 알림, `/lilo test`는 계속 전송됩니다.
한 번 성공하면 브레이커가 닫힙니다.

큐가 가득 차면 요청은 폐기되고 카운터에 집계됩니다. 폐기되거나 건너뛴 요청은
`/lilo status`에서 확인할 수 있습니다.

## 업그레이드

새 버전은 서버를 정지한 상태에서 설치한 뒤 다시 시작합니다.

1. 서버를 정지합니다.
2. `plugins`의 기존 JAR를 새 JAR로 교체합니다.
3. 서버를 시작합니다.
4. `/lilo status`와 `/lilo test`를 실행합니다.

`config.yml`은 보수적으로 제자리에서 갱신됩니다. LILO는 시작 시 정확히 20개로
이루어진 비밀이 아닌 기본값 집합을 확인하고, 그중 파일에 없는 항목만 추가한 뒤
저장합니다. 이미 지정한 값은 절대 덮어쓰지 않고, 직접 추가한 알 수 없는 키도
보존되며, 마이그레이션이 `api.secret-key`를 기록하거나 채워 넣는 일은 없습니다.
누락된 항목이 없으면 파일을 건드리지 않습니다. 항목이 추가되면 콘솔에 개수가
기록됩니다. 20개가 모두 없던 파일이라면 다음과 같이 표시됩니다.

```
Migrated config.yml by adding 20 non-secret default key(s)
```

누락된 키는 시작 시 경고로도 나열되며, 없는 값에 대해서는 내장 기본값이
사용됩니다.

## 제한 사항

- LILO는 전송자일 뿐입니다. 지도, 대시보드, 저장, 접근 제어, 보존 기능은 제공하지
  않습니다. 모두 수신 서비스의 몫입니다.
- 서버당 위치 수신 엔드포인트는 하나입니다. 여러 URL로 동시에 보내는 기능은 없습니다.
- 추적 상태는 메모리에 있습니다. `/lilo pause`는 `config.yml`에 기록되지 않으므로,
  재시작하면 파일의 `tracking.enabled` 값으로 돌아갑니다.
- 디스크에 버퍼링하지 않습니다. 엔드포인트가 중단된 동안의 업데이트는 재전송되지
  않고 사라집니다. 주기적 위치 푸시는 재시도하지 않으며, 접속 이벤트와 오프라인
  알림만 재시도합니다.
- 큐가 가득 차 폐기된 요청은 집계만 되고 다시 보내지 않습니다.
- 은신(vanish) 처리는 `vanished` 메타데이터 키와 투명 상태 플래그에 의존합니다.
  둘 다 사용하지 않는 은신 플러그인은 LILO에서 플레이어를 숨기지 못합니다.
- 전송은 최선 노력 방식입니다. LILO는 무엇을 보냈고 무엇이 실패했는지 보고할 뿐,
  수신 측의 처리 결과를 보장하지 않습니다.
- 자바 25에서 Paper 26.2와 26.3의 동작을 확인했습니다.

## 문제 해결

| 증상 | 유력한 원인 | 조치 |
|---|---|---|
| 로그에 `LILO HTTP client was not started` | 설정 검증 실패 | `/lilo status`를 실행하면 오류가 하나씩 표시됩니다. 수정 후 `/lilo reload`를 실행하세요. |
| `api secret is missing or still uses the placeholder value` | 시크릿 미설정 또는 `your-secret-key-here` 그대로 | 서버 시작 전에 `LILO_SECRET_KEY`를 설정하거나 `api.secret-key`를 지정하세요. |
| `api secret must contain at least 32 characters` | 시크릿이 너무 짧음 | 32자 이상의 시크릿을 사용하세요. |
| `api.url must use https for non-loopback hosts` | 원격 호스트로의 평문 HTTP | `https`로 바꾸거나, 위험을 감수한다면 `api.allow-insecure-http: true`를 설정하세요. |
| `/lilo test`가 401 또는 403으로 실패 | 시크릿 불일치, 또는 수신 측이 본문 시크릿을 요구 | 양쪽 시크릿이 같은지 확인하세요. 레거시 수신 측이라면 `api.include-secret-in-body: true`를 설정합니다. |
| `/lilo test`가 404로 실패 | 기본 URL이 잘못됨 | `api.url`은 기본 경로여야 합니다. LILO가 `/players/push`, `/players/{uuid}/offline`, `/players/current`를 덧붙입니다. |
| `/lilo test`는 성공하는데 위치가 오지 않음 | 추적 대상 플레이어가 없음 | `/lilo status`에서 추적 가능 인원을 확인한 뒤 `players.tracked-worlds`, `lilo.bypass`, `exclude-permissions`, `hidden-gamemodes`를 점검하세요. |
| 추적이 `DISABLED`로 표시됨 | `tracking.enabled`가 `false`이거나 일시 정지 상태 | `/lilo resume`을 실행하거나 `tracking.enabled: true`로 바꾸고 리로드하세요. |
| 서킷 브레이커가 `OPEN`으로 표시됨 | 엔드포인트에 대한 반복 실패 | 수신 서비스를 복구하세요. 한 번 성공하면 브레이커가 닫힙니다. |
| `HTTP queue is full; dropped request` | 작업 스레드가 감당할 수 없는 요청량 | `performance.max-queued-requests`나 `performance.thread-pool-size`를 늘리거나 `tracking.update-interval`을 길게 하세요. |
| 환경 변수가 무시됨 | 서버 시작 후에 설정했거나 이름이 다름 | 시작 전에 프로세스 환경에 설정하고 `api.secret-env` 값을 확인하세요. |
| 특정 플레이어가 지도에 보이면 안 됨 | 해당 플레이어가 추적 대상임 | `lilo.bypass`를 부여하거나 `players.exclude-permissions`에 권한을 추가하세요. |
| 커스텀 월드가 추적되지 않음 | 선택자가 일치하지 않음 | 레거시 이름이나 정규 키를 `players.tracked-worlds`에 추가하고, 페이로드에 특정 레거시 이름이 필요하면 `players.world-aliases`에 매핑하세요. |

더 자세히 확인하려면 `logging.debug: true`와 `logging.log-success: true`를 잠시
켜세요. 디버그 로깅을 켜면 반복 실패 메시지의 10초 제한이 해제됩니다.

## 지원

- 소스: https://github.com/tdbgo/lilo-minecraft-plugin
- 이슈: https://github.com/tdbgo/lilo-minecraft-plugin/issues
- 변경 이력: [CHANGELOG.md](CHANGELOG.md)
- Modrinth 게시 참고 자료: [docs/MODRINTH.md](docs/MODRINTH.md)

문제를 보고할 때는 LILO 버전, Paper와 자바 버전, 관련 콘솔 로그, API URL을 가린
`/lilo status` 출력을 함께 제공하세요. 시크릿은 절대 이슈에 붙여 넣지 마세요.

## 라이선스

LILO 프로젝트 코드와 자료는 [MIT License](LICENSE)로 배포되며 저작권은
Copyright (c) 2026 Playcity입니다. 서드파티 구성 요소는 각자의 업스트림 라이선스를
따릅니다. Gson 2.14.0은 Apache License 2.0으로 번들되어
`com.playcity.lilo.lib.gson`으로 재배치되어 있습니다. 자세한 내용은
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)와 [NOTICE](NOTICE)를 참고하세요.
