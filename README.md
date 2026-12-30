# SUCERRY Friends 🍒

Android용 SillyTavern 전용 뷰어 · v1.2.8

체리 / 클로버 / 하트 중 원하는 젤리 테마를 골라 사용하는 앱입니다. SillyTavern 서버 자체를 설치하거나 AI API를 제공하는 앱은 아닙니다. Android 8.0(API 26) 이상에서 설치할 수 있으며, 지문 인증은 Android 11 이상에서 강력한 생체 인증이 등록되어 있을 때 사용할 수 있습니다.

## v1.2.8

키보드 오작동 방지, 전송 후 키보드 닫기, 초안 수동 복구, 메시지 선택 및 설정 화면을 개선했습니다. 기존 설치에서는 앱 업데이트 → 새 버전 확인을 누르세요. 공개 배포 저장소가 미등록이면 `iamcaepting-lgtm/SUCERRY-Friends`를 한 번 등록하세요.

## 친구들 사용 방법

1. 배포자가 안내한 GitHub 저장소의 **Releases**에서 `SUCERRY-Friends-v1.2.8.apk`를 받습니다. 소스 ZIP 또는 Actions ZIP을 설치하는 것이 아닙니다.
2. Android가 요청하면 APK를 연 앱에 한해 '알 수 없는 앱 설치'를 허용합니다. 설치 후 필요하지 않으면 해당 권한을 다시 끕니다.
3. 처음 실행하면 앱 잠금용 비밀번호를 설정합니다(숫자 6자리 이상 권장, 동일하게 두 번 입력). 서버 계정 비밀번호와는 별개입니다.
4. 젤리 테마를 고르고 서버를 선택합니다. 테마는 나중에도 하트 설정 버튼 → 화면 & 성능 → 젤리 테마에서 바꿀 수 있습니다.
5. 각자 이미 운영 중인 서버에 연결합니다. 앱의 서버 설정은 기존 SillyTavern 서버의 데이터나 접근 제한을 수정하지 않습니다.

| 테마 | 설정 버튼 | 숫자 키패드 |
|---|---|---|
| 체리 | 핑크 하트 + 체리 | 핑크 젤리 하트 |
| 클로버 | 연두 하트 + 네잎클로버 | 연두 젤리 원형 |
| 하트 | 하늘 하트 + 별 | 하늘 젤리 별 |

테마는 앱 자체 설정창, 잠금화면, 강조색 및 떠 있는 버튼에 적용됩니다. 기존 SillyTavern 테마(CSS), 앱 런처 아이콘 및 공통 로딩 일러스트는 바뀌지 않습니다. 앱의 테마를 바꿔도 서버 재접속이나 페이지 새로고침은 필요하지 않습니다.

### 서버 연결

- **Termux**: 기본 주소 `http://127.0.0.1:8000/`에서 본인의 서버를 먼저 실행합니다. 설정 → 서버 연결 → Termux 실행 설정에서 시작 명령어를 바꿀 수 있습니다. 외부 명령 실행을 지원하는 Termux 버전만 별도 권한 및 Termux의 외부 실행 설정 후 자동 시작을 사용할 수 있습니다(기본 OFF). 지원하지 않는 버전에서는 명령 복사 및 수동 실행, 위젯을 사용합니다.
- **PC / Tailscale**: 각자의 HTTPS 또는 Tailscale IPv4 HTTP 서버 주소를 등록합니다. Tailscale을 사용하는 경우 HTTPS로 설정된 Tailscale Serve 주소 등을 사용할 수 있습니다. Tailscale VPN 연결은 별도로 필요합니다.
- **Oracle Cloud**: 각자의 HTTPS 또는 Tailscale IPv4 HTTP 서버 주소를 등록합니다. 기존 서버 인증 및 네트워크 접근 제한을 유지합니다. 서버가 실행 중이어야 접속할 수 있습니다.
- HTTPS는 신뢰할 수 있는 인증서가 필요합니다. HTTP는 Tailscale IPv4 범위(100.64.0.0/10)의 직접 IP 주소만 등록할 수 있습니다. VPN 연결 여부는 사용자가 확인해야 합니다. 일반 공인 IP 및 LAN HTTP, 하위 경로 URL, 자체 서명 인증서 우회는 지원하지 않습니다. Android 네트워크 설정은 CIDR을 지원하지 않아 cleartext를 허용하고 앱의 주소 검증 및 WebView 요청 필터로 제한합니다. 이 필터는 모든 리다이렉트나 WebSocket을 완전히 통제하는 보안 경계가 아닙니다. 포트 개방이나 인증 해제를 요구하지 않습니다. 원격 전원 관리/SSH/API 키 연동은 미구현입니다.
- Termux용 기본 명령은 `cd ~/SillyTavern && SILLYTAVERN_BROWSERLAUNCH_ENABLED=false bash start.sh`입니다. 설치 경로가 다른 경우 직접 변경하세요. 서버가 켜진 뒤 앱으로 돌아와 다시 연결하면 됩니다.

### 선택: Termux 홈 화면 원터치 실행

아래 스크립트는 사용자가 직접 Termux에서 실행하는 것입니다. 먼저 기존 서버 설치 경로와 포트(8000)를 확인합니다. 기존 개인용 바로가기는 수정하지 않습니다.

```bash
mkdir -p ~/.shortcuts
cat > ~/.shortcuts/SUCERRY-FRIENDS-START <<'SCRIPT'
#!/data/data/com.termux/files/usr/bin/bash
cd "$HOME/SillyTavern" || exit 1
ready() {
  curl --noproxy '*' -s -o /dev/null --connect-timeout 1 --max-time 2 http://127.0.0.1:8000/
}
open_app() { am start -n com.sucerry.friends/.MainActivity; }
if ready; then open_app; exit 0; fi
(
  for ((i=0; i<120; i++)); do
    if ready; then open_app; exit 0; fi
    sleep 1
  done
) &
waiter=$!
trap 'kill "$waiter" 2>/dev/null || true' EXIT
export SILLYTAVERN_BROWSERLAUNCH_ENABLED=false
bash start.sh
SCRIPT
chmod +x ~/.shortcuts/SUCERRY-FRIENDS-START
```

홈 화면에서 Termux Shortcut(1×1)을 추가하고 `SUCERRY-FRIENDS-START`를 선택합니다. Termux 위젯/Android의 버전에 따라 자동 앱 열기가 제한될 수 있습니다. 기존 데이터가 들어 있는 Termux를 삭제하거나 재설치할 필요가 없습니다. 이 스크립트는 앱의 별도 위젯을 만들지 않습니다.

### 앱 기능과 제한

- Android 9 이상에서 서버 연결을 기다리는 동안 고양이가 하트를 향해 점프합니다. 시스템 애니메이션이 꺼져 있으면 기존 그림이 표시됩니다.
- 사진과 JSON을 시스템 파일 선택기로 불러옵니다. 여러 형식이 섞이면 모든 파일이 보이므로 해당 메뉴에 맞는 형식을 선택하세요.
- 설정 → 나의 채팅 → 메시지 선택 삭제에서 필요한 메시지만 골라 삭제합니다. 선택한 메시지의 스와이프도 삭제되며 되돌릴 수 없습니다. 지원되는 SillyTavern 버전에서 사용하세요.
- Android 13 이상에서 스크린샷 차단을 끄면 채팅 긴 캡처로 최근 대화를 최대 4화면까지 갤러리에 저장할 수 있습니다. 갤러리 사진에는 앱 잠금이 적용되지 않습니다. 시스템 긴 캡처 지원은 기기마다 다릅니다.
- Vertex 연결 1회 재시도는 기본 OFF입니다. 설정 → 나의 채팅 → 입력칸 터치 시에만 키보드 열기는 기본 ON입니다. 기존 st-keyboard-guard 확장은 앱에서 중복 실행되지 않도록 기본 설치 경로에서 제외됩니다. 별도 이름으로 설치했다면 확장을 끄고 새로고침하세요.

- 일반 / 초경량 모드, 뷰어 크기, 읽던 위치 기억, 이동식 하트 설정 버튼, PIN 및 생체 인증, 자동 잠금, 최근 앱 미리보기 보호, 선택적 스크린샷 차단.
- 캐릭터 알림은 기본 OFF이며, 켜더라도 개인 이름/문구가 내장되어 있지 않습니다. 원하는 캐릭터와 문구를 직접 지정할 수 있습니다. 잠금화면에는 일반 알림을 표시하고 기본적으로 캐릭터 이름을 숨깁니다. Android 알림 설정에 따라 팝업 여부가 달라집니다.
- 백그라운드 생성 유지, 알림 및 자동 번역 감지, 읽던 위치 복원은 기기/서버/확장에 따라 달라질 수 있습니다. 강제 종료 후 생성 유지나 특정 채팅방 바로 이동은 보장하지 않습니다. 읽던 위치는 현재 로드된 메시지 범위 내에서만 복원됩니다.
- 메시지 자동 임시저장, 실험실, 마지막 채팅방 자동 실행, 서버 이중 잠금 기능은 없습니다.
- 소스에 별도의 분석/광고 SDK나 중앙 채팅 수집 기능은 없습니다. 본인의 SillyTavern 서버 및 그 서버의 AI API/확장 기능에는 기존 설정에 따라 데이터가 전달됩니다. 앱 PIN은 앱 화면에 대한 보호이며 서버 인증을 대체하지 않습니다. 콘솔 진단은 로컬에 보관되며 자동 가림이 모든 개인정보를 제거하는 것은 아니므로 공유 전에 반드시 검토하세요.

### 앱 내부 업데이트

하트 → 앱 업데이트 → 공개 배포 저장소에 **배포자가 알려 준 공개 GitHub 저장소 URL** 또는 `owner/repository`를 한 번 등록합니다. 토큰은 필요하지 않습니다. 설정되지 않은 상태에서는 GitHub에 연결하지 않습니다. 자동 확인은 기본 OFF입니다. 새 릴리스에는 APK와 `SHA256SUMS.txt`가 모두 있어야 합니다. 앱은 다운로드 해시, 패키지명, 증가한 버전, 현재 설치 앱과 같은 인증서 서명을 확인한 뒤 Android의 사용자 승인 설치 화면을 엽니다.

배포 저장소 주소는 소스/APK에 고정하지 않았습니다. 다른 저장소에서 받은 빌드로 바꿔 설치하려면 서명이 같아야 합니다. 공개 저장소의 릴리스 다운로드는 로그인 없이 가능하지만 GitHub API 요청 제한이나 네트워크 문제로 확인에 실패할 수 있습니다.

## 배포자: GitHub에서 처음 APK 만들기

**기존 개인용 저장소에 덮어쓰지 마세요.** 이 프로젝트의 독립 패키지명은 `com.sucerry.friends`입니다. 별도의 새 저장소와 새 서명키를 사용합니다. 첫 빌드와 점검은 비공개 저장소에서 진행한 뒤 공개하는 것을 권장합니다. 공개 저장소는 계정명, 커밋 작성자 정보, 릴리스 기록도 공개될 수 있습니다. GitHub Settings → Emails에서 이메일 비공개 옵션을 확인하세요. 계정 노출도 원하지 않는다면 별도의 배포 계정을 사용하세요.

### 1. 파일 업로드

새 저장소 이름 예: `SUCERRY-Friends`. README 자동 생성은 생략하고 이 ZIP의 압축을 푼 최상위 파일들을 모두 올립니다. 숨김 폴더 `.github/workflows/build.yml`과 `.gitignore`도 포함해야 합니다. **이 ZIP에 포함된 파일만** 올리세요. 개인용 프로젝트, Termux 폴더, 설정 파일, 채팅 백업, 로그, 비밀번호, 토큰 또는 키스토어 파일을 함께 올리지 마세요.

### 2. 새 배포용 서명키 만들기 (Windows PowerShell, JDK 17 이상)

아래는 배포자만 1회 실행합니다. 개인용 서명키를 재사용하지 않습니다. 새로 정한 강력한 비밀번호를 입력하고 안전하게 오프라인 백업합니다.

```powershell
$dir = Join-Path $env:USERPROFILE 'SUCERRY-Friends-signing'
New-Item -ItemType Directory -Force $dir | Out-Null
Set-Location $dir
keytool -genkeypair -v -keystore friends-release.jks -storetype PKCS12 -alias sucerry-friends -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=SUCERRY Friends'
keytool -exportcert -keystore friends-release.jks -alias sucerry-friends -file friends-cert.der
(Get-FileHash friends-cert.der -Algorithm SHA256).Hash.ToLowerInvariant() | Set-Clipboard
```

마지막 명령은 공개 가능한 **인증서 지문**만 복사합니다. 새 저장소 Settings → Secrets and variables → Actions → Variables → New repository variable에서 `FRIENDS_CERT_SHA256` 값으로 저장합니다.

다음 명령은 **개인 서명키 전체**를 Base64로 클립보드에 복사하므로 다른 곳에 붙여넣으면 안 됩니다.

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Join-Path $dir 'friends-release.jks'))) | Set-Clipboard
```

새 저장소의 Settings → Secrets and variables → Actions → Secrets에서 아래 네 개를 각각 등록합니다. Variables와 Secrets를 혼동하지 마세요.

| Secret 이름 | 값 |
|---|---|
| FRIENDS_KEYSTORE_B64 | 위 Base64 값 |
| FRIENDS_STORE_PASSWORD | 새 배포용 키스토어 비밀번호 |
| FRIENDS_KEY_ALIAS | `sucerry-friends` |
| FRIENDS_KEY_PASSWORD | PKCS12 키 비밀번호(일반적으로 저장소 비밀번호와 동일) |

Base64는 암호화가 아닙니다. 키를 저장소 파일이나 릴리스에 올리지 말고, 클립보드도 사용 후 비우세요. 키스토어는 모든 후속 버전의 서명에 필요합니다. 해당 저장소에 신뢰하지 않는 사람에게 쓰기 권한을 부여하지 마세요. 워크플로가 변경될 때는 Secrets가 외부로 유출되지 않는지 검토한 후에만 실행하세요.

### 3. 첫 시험 빌드

Actions → **Build SUCERRY Friends signed APK** → Run workflow → main, `publish` 체크 해제 → 실행. 빌드 성공 시 Artifacts의 `SUCERRY-Friends-signed-apk` ZIP을 내려받아 압축을 풀고, 그 안의 APK로 시험합니다. 개인용 앱은 삭제하지 않고 같이 설치할 수 있습니다. 최소한 서버 선택·세 테마·PIN·지문·타이핑·알림·자체 업데이트 메뉴를 테스트하세요.

### 4. 친구에게 배포

시험 성공 후 새 저장소를 공개할지 결정하고 공개 전 커밋과 로그를 검토하세요. `publish` 체크 후 워크플로를 다시 실행하면 해당 버전이 Releases에 게시됩니다. 같은 버전의 릴리스가 이미 있으면 워크플로는 덮어쓰지 않습니다. 친구들에게는 새 저장소의 Releases 링크만 보내면 됩니다. 서명키, Secrets, 개인용 저장소 접근 권한은 공유하지 않습니다.

### 5. 다음 버전

`gradle.properties`에서 APP_VERSION_NAME과 APP_VERSION_CODE를 모두 올리고 `MainActivity.VERSION`도 동일하게 바꾼 뒤 동일한 배포용 서명키로 빌드합니다. Android는 서명이 달라진 APK를 기존 앱 위에 업데이트할 수 없습니다.

## 검증 상태

기존 개인용 v1.0.0의 소스를 기반으로 만든 별도 배포용 첫 시험판입니다. 이 ZIP에는 APK나 서명키가 들어 있지 않습니다. Android SDK/Gradle로 실제 빌드하고 기기에서 테스트한 후에만 배포하세요. 소스 개인정보 검사는 과거 GitHub 커밋이나 실제 설치 후 개인이 입력한 데이터의 검사와는 별개입니다.
