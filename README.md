# X-WARE Android

> YouTube 뮤직 플레이어 — Android WebView 앱  
> **Android Studio 없이** GitHub Actions로 APK를 빌드합니다.

---

## ✅ 빌드 방법 (GitHub Actions 이용)

아래 순서대로 따라하면 **약 5분** 만에 APK 파일을 받을 수 있습니다.

---

### 📌 1단계 — GitHub에 저장소 만들기

1. [github.com](https://github.com) 접속 후 로그인
2. 오른쪽 위 **`+`** 버튼 → **New repository** 클릭
3. Repository name: `xware-android` (이름은 자유)
4. **Private** 선택 (소스코드 비공개)
5. **Create repository** 클릭

---

### 📌 2단계 — Visual Studio 2022에서 파일 업로드

**방법 A: VS2022에서 Git으로 올리기 (추천)**

1. VS2022 실행
2. 상단 메뉴 **Git → Clone Repository**
3. 방금 만든 GitHub 저장소 URL 붙여넣기  
   예: `https://github.com/내아이디/xware-android`
4. 로컬 경로 선택 후 **Clone** 클릭
5. **Solution Explorer**에서 클론된 폴더에  
   이 ZIP 파일의 **내용물 전체**를 복사해 넣기
   - `app/`, `build.gradle`, `settings.gradle`,  
     `gradle.properties`, `.github/`, `gradlew`, `gradlew.bat`
6. VS2022 하단 **Git Changes** 탭 클릭
7. **Stage All** → 커밋 메시지 입력 (예: `초기 업로드`) → **Commit All**
8. **Push** 버튼 클릭

**방법 B: GitHub 웹사이트에서 직접 올리기**

1. 저장소 페이지에서 **uploading an existing file** 클릭
2. ZIP 파일 압축 해제 후 파일 전체를 드래그&드롭
3. **Commit changes** 클릭

---

### 📌 3단계 — 자동 빌드 확인

파일을 push하면 GitHub가 자동으로 빌드를 시작합니다.

1. GitHub 저장소 페이지 → **Actions** 탭 클릭
2. **"X-WARE Android APK 빌드"** 워크플로우 클릭
3. 주황색 원 🟡 = 빌드 중, 초록색 ✅ = 완료
4. 빌드 시간: 처음엔 약 4~6분, 이후엔 1~2분 (캐시)

---

### 📌 4단계 — APK 다운로드

1. 초록색 체크 ✅ 클릭 → 빌드 상세 페이지
2. 스크롤 내리면 **Artifacts** 섹션
3. **XWare-debug-apk** 다운로드 클릭
4. ZIP 파일 안에 `app-debug.apk` 파일 있음

---

### 📌 5단계 — 안드로이드 기기에 설치

1. `app-debug.apk` 파일을 기기로 복사 (USB 또는 카카오톡 등)
2. 기기에서 파일 탭 → APK 파일 실행
3. **"알 수 없는 앱 설치"** 허용 팝업 → **허용** 클릭
4. 설치 완료 → X-WARE 앱 실행!

> ⚠️ 설치 전 기기 설정에서  
> **설정 → 보안 → 알 수 없는 앱 설치 허용**을 켜야 합니다.

---

## 🔄 파일 수정 후 재빌드

`app.js`, `index.html`, `style.css` 등을 수정한 뒤:

1. VS2022 **Git Changes** → **Stage All** → **Commit** → **Push**
2. GitHub Actions가 자동으로 새 APK 빌드

---

## 📋 지원 기능

| 기능 | 상태 |
|------|------|
| YouTube 음악 검색 | ✅ |
| 음악 재생 (IFrame API) | ✅ |
| 가사 동기화 (lrclib) | ✅ |
| 즐겨찾기 | ✅ |
| 재생 대기열 | ✅ |
| 플레이리스트 | ✅ |
| 셔플 / 반복 | ✅ |
| 볼륨 / 에코 | ✅ |
| Now Playing 화면 | ✅ |
| 오버레이 모드 (인앱) | ✅ |
| 하단 탭 내비게이션 | ✅ (Android 전용) |
| 다크 배경 오브 애니메이션 | ✅ |

---

## ❓ 자주 묻는 문제

**Q. Actions 탭에 빨간 ❌ 가 표시돼요**  
→ 빌드 실패입니다. 빨간 X 클릭 → 로그 확인  
→ 대부분 `build.gradle` 들여쓰기 오류이므로 파일을 다시 확인하세요.

**Q. APK 설치 후 "파싱 오류"가 나와요**  
→ 기기 Android 버전이 7.0(API 24) 미만입니다. 현재 최소 Android 7.0 이상 지원.

**Q. 음악이 재생되지 않아요**  
→ YouTube 정책상 일부 국가/네트워크에서 제한될 수 있습니다.  
→ 다른 곡으로 시도하거나 VPN 사용.
