# Smart Tomcat 연동

## IntelliJ 플러그인 설치

1. `File > Settings > Plugins`를 엽니다.
2. Marketplace에서 `Smart Tomcat`을 검색합니다.
3. 설치 후 IntelliJ를 재시작합니다.

## Tomcat 설정

1. `Run > Edit Configurations...`를 엽니다.
2. `+ > Smart Tomcat`을 선택합니다.
3. 아래 값으로 설정합니다.

| 항목 | 값 |
| --- | --- |
| Tomcat Server | 로컬 Tomcat 10.x 경로 |
| Deployment Directory | `D:\WORKSPACE_IJ\project13F\src\main\webapp` |
| Context Path | `/thirteen-f-radar` |
| Server Port | `8080` |
| VM Options | `-Dfile.encoding=UTF-8` |

Smart Tomcat 설정에서 module/classpath 선택 항목이 보이면 `project13F` 모듈을 선택합니다.

## 실행 URL

Smart Tomcat 실행 후 아래 주소로 접속합니다.

```text
http://localhost:8080/thirteen-f-radar/
```

## Gradle WAR 빌드

```powershell
gradle clean bootWar
```

빌드 결과는 아래 파일입니다.

```text
build/libs/thirteen-f-radar.war
```

현재 프로젝트에는 Gradle wrapper가 없으므로 `gradle` 명령을 쓰려면 Gradle을 설치하거나 IntelliJ의 Gradle import 기능을 사용합니다.
