# LILO bStats

| 항목 | 값 |
|---|---|
| 공식 프로젝트 | [playcity-lilo](https://bstats.org/plugin/bukkit/playcity-lilo/35855) |
| 소유 계정 | tdb |
| 플랫폼 | Bukkit / Spigot / Paper |
| 서비스 ID | `35855` |

## 통계 읽기

대시보드의 **Servers**는 보고에 참여한 서버 수, **Players**는 보고 시점에 해당 서버에 접속 중인 전체 인원입니다. Minecraft 버전과 LILO 버전별 분포도 확인할 수 있습니다. 차트는 30분 단위로 갱신됩니다. 개별 서버명·주소와 플레이어별 접속 이력은 공개되지 않습니다. LILO는 위치, 플레이어 UUID, 지도 API 인증 정보를 bStats로 보내지 않습니다.

## 운영 설정

`/lilo status`의 bStats 항목에서 `initialized (standard charts)`는 공식 SDK가 시작됐다는 뜻입니다. 서버 전체의 수집을 끄려면 `plugins/bStats/config.yml`에서 `enabled: false`를 설정하고 Paper를 재시작합니다. 적용 후 상태는 `disabled in bStats/config.yml`입니다. 위치 API의 전송 설정은 별도로 관리합니다. [서버 운영자용 공식 안내](https://bstats.org/docs/server-owners)

## 배포 담당자

서비스 ID는 [PluginMetrics.java](../src/main/java/com/playcity/lilo/stats/PluginMetrics.java)에 포함되어 있습니다. 이후 LILO 업데이트도 동일한 프로젝트 ID를 사용합니다. 프로젝트 정보는 [공식 API](https://bstats.org/api/v1/plugins/35855)에서 확인할 수 있습니다.

## English

LILO ships the official bStats Bukkit SDK with service ID `35855`. The public **playcity-lilo** dashboard shows aggregate reporting servers, concurrent online players and version distributions. To opt out server-wide, set `enabled: false` in `plugins/bStats/config.yml` and restart Paper. Check `/lilo status` for the local SDK state.
