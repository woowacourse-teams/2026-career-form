# 서버 HTTPS 도메인과 인증서

> Topic: https-domains
> Status: Current
> Current: [CF-558 새 AWS 계정의 서버 구성과 접속](../../raw/issues/CF-558/documents/servers.md)
> History: [CF-429 서버 HTTPS 도메인과 확장 HTTPS 전환 준비](../../raw/issues/CF-429/documents/https-domains.md); [CF-558 새 AWS 계정의 서버 구성과 접속](../../raw/issues/CF-558/documents/servers.md)
> Updated: 2026-12-20

## 현재 상태

운영은 `https://career-form.duckdns.org`, 개발은 `https://career-form-dev.duckdns.org`로 응답한다. 서버마다 백엔드 하나가 18080에서 돌고 Nginx가 앞에 있다. 스테이징 도메인은 없다. 2026-12-19에 새 서버로 옮기면서 두 도메인이 새 서버의 탄력적 IP를 가리키게 했고, 인증서(Let's Encrypt)는 서버마다 Certbot Nginx 플러그인으로 다시 받았다. 만료일은 서버에서 `sudo certbot certificates`로, 자동 갱신은 `systemctl list-timers`의 Certbot 타이머로 확인한다.

HTTP→HTTPS 리다이렉트는 없다. HTTP 주소로 관리 화면을 쓰는 사람이 있고, HTTPS로 넘기려면 앱의 프록시 설정까지 바꿔야 한다. Nginx 설정은 저장소의 `infra/nginx/`에 있고 인증서는 서버 안에만 있다([CF-558 근거](../../raw/issues/CF-558/documents/servers.md)).

HTTPS 전환 배포 때는 스토어 빌드의 `VITE_API_BASE_URL`을 HTTPS 도메인으로 바꾸고, `host_permissions` 변경에 따른 권한 재승인을 안내하고, 새 버전 보급을 확인한 뒤에 리다이렉트를 건다. 서버를 다시 만들 때의 인증서 순서는 `infra/REBUILD.md`의 "앱 서버"를 따른다. HTTPS 전환의 단계별 목록은 [CF-429 근거](../../raw/issues/CF-429/documents/https-domains.md)에 있다.

## 변경 이유

서버 교체 뒤 확장과 관리 화면을 HTTPS로 쓰려고 세 환경에 도메인과 인증서를 붙였다. 도메인, 만료일, 서버 안에만 있는 설정, 나중 배포 순서가 어디에도 기록되지 않아 CF-429에서 남긴다. CF-558에서 새 서버의 구성으로 바꾸고 Nginx 설정을 저장소에 넣었다.

## 관련 지식

- [확장 프로그램 릴리스](extension-release.md)
- [배포 Runbook](deployment-runbook.md)
- [앱 서버 접속과 OS 보안 업데이트](app-host-maintenance.md)
- Wiki 밖 정본: [서버를 다시 만드는 순서](../../../infra/REBUILD.md)
- [확장·백엔드 호환 배포](release-compatibility.md)
