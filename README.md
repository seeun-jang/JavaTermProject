<div align="center">

![LOOP AI Manager — Java Swing · JDBC · Oracle](docs/images/cover-light.svg)

**JAVA 기초 · 기말고사 대체 과제**

민경주 교수님 · 인공지능소프트웨어학과 1학년  
2601110299 장세은

---

# LOOP AI Manager

**질문에서 이해까지, 배움을 연결하다.**

**연계 프로젝트 · LOOP AI 웹 서비스**  
[웹 서비스 바로 체험하기 (Render)](https://loop-ai-db.onrender.com/) · [웹 프로젝트 소스코드](https://github.com/seeun-jang/LOOP-AI-DB)

> **교수님께 안내:** 위 링크는 데이터베이스 실무 과목에서 개발한 **LOOP AI 웹 버전(FastAPI + Supabase PostgreSQL)**입니다. 이 저장소의 **Java 기초 기말과제는 Java Swing + JDBC + Oracle로 구현한 별도 데스크톱 프로그램**으로, 웹 링크에서는 Java GUI가 실행되지 않습니다. Java 프로그램의 실제 작동 화면과 소스코드는 아래 [실행 화면](#실행-화면)과 [실행 방법](#실행-방법)에서 확인할 수 있습니다. Render 무료 서버는 첫 접속이 다소 느릴 수 있습니다.

Java Swing과 Oracle JDBC로 구현한 학습 관리 데스크톱 애플리케이션

`Java 17+` · `Swing` · `JDBC` · `Oracle` · `Maven`

[실행 화면](#실행-화면) · [주요 기능](#주요-기능) · [실행 방법](#실행-방법) · [제출 자료](#제출-자료)

</div>

---

## 프로젝트 소개

LOOP AI의 학습 데이터를 한곳에서 관리하는 관리자 프로그램입니다. 회원, 학습 주제, 학습 세션을 Oracle 데이터베이스에 저장하고, 화면에서 등록·조회·수정·삭제할 수 있습니다.

화이트와 차콜을 중심으로 목록과 입력 폼을 나란히 배치했습니다. 화면은 **주제 관리 → 회원 관리 → 학습 세션**으로 연결되며, JDBC를 사용하는 저장소와 Swing 화면을 분리해 기능을 확장할 수 있도록 구성했습니다.

> **구현 범위**: Java 데스크톱 앱의 회원·주제·세션 CRUD입니다. 메시지·학습 문제·풀이·프롬프트 실험은 DB 설계에 포함되며, 이 앱에서 AI 응답을 생성하는 기능은 구현 범위에 포함하지 않습니다.

## 실행 화면

### 01 · 학습 주제 관리

주제 목록을 검색·정렬하고, 주제명과 설명을 등록하거나 수정합니다. 선택한 행의 내용은 오른쪽 폼에 표시됩니다.

![Oracle에서 조회한 학습 주제 목록과 수정 화면](docs/images/topics.png)

### 02 · 회원 관리

회원 정보를 조회하고 새 회원을 등록합니다. 이름·이메일을 수정할 때 기존 비밀번호 해시는 유지하며, 비밀번호는 목록에 표시하지 않습니다.

![회원 관리 목록과 신규 회원 등록 폼](docs/images/members.png)

### 03 · 학습 세션 관리

회원과 학습 주제를 연결하고, 세션 제목과 학습 상태를 관리합니다. 회원이 없으면 등록 안내를 표시하고 세션 등록을 비활성화합니다.

![회원이 없는 경우의 안내가 표시된 학습 세션 화면](docs/images/sessions.png)

<sub>위 이미지는 실제 Swing 프로그램의 실행 화면입니다. 촬영 시점에는 회원·세션이 0건이었으며, CRUD 검증에 사용한 임시 데이터는 롤백해 저장하지 않았습니다.</sub>

## 주요 기능

| 관리 영역 | 등록 | 조회 | 수정 | 삭제 |
| :--- | :--- | :--- | :--- | :--- |
| 학습 주제 | 주제명·설명 | 목록·검색·정렬 | 주제명·설명 | 연결된 세션이 없는 주제 |
| 회원 | 아이디·이름·이메일·신규 비밀번호 | 비밀번호를 제외한 회원 목록 | 이름·이메일 | 연결된 학습 기록이 없는 회원 |
| 학습 세션 | 회원·주제·제목 | 회원명·주제명과 함께 조회 | 제목·진행 상태 | 대화·문제가 없는 세션 |

**데이터 보호**

- `PreparedStatement`로 SQL 매개변수를 바인딩합니다.
- 트랜잭션과 자원 정리로 처리 실패 시 변경을 되돌립니다.
- 새 회원의 비밀번호는 임의 salt를 사용하는 PBKDF2-SHA256으로 해시합니다.
- 기존 비밀번호와 학습 기록을 보존하고, 연쇄 삭제로 이어질 수 있는 삭제는 차단합니다.
- 동시 수정·삭제를 감지해 이전 화면의 값으로 덮어쓰는 상황을 방지합니다.
- DB 처리는 `SwingWorker`에서 실행해 조회 중에도 화면이 응답하도록 구성했습니다.

## 데이터베이스 설계

전체 설계는 **8개 테이블**, **8개 기본키**, **7개 외래키**로 구성됩니다.

```mermaid
erDiagram
    LOOP_USERS ||--o{ LOOP_SESSIONS : creates
    LOOP_TOPICS ||--o{ LOOP_SESSIONS : categorizes
    LOOP_SESSIONS ||--o{ LOOP_MESSAGES : contains
    LOOP_SESSIONS ||--o{ LOOP_QUESTIONS : contains
    LOOP_QUESTIONS ||--o{ LOOP_ATTEMPTS : receives
    LOOP_USERS ||--o{ LOOP_PROMPT_EXPERIMENTS : runs
    LOOP_PROMPT_EXPERIMENTS ||--o{ LOOP_EXPERIMENT_RESULTS : produces
```

| 테이블 | 저장 내용 |
| :--- | :--- |
| `LOOP_USERS` | 회원 아이디, 비밀번호 해시, 이름, 이메일 |
| `LOOP_TOPICS` | 학습 주제와 설명 |
| `LOOP_SESSIONS` | 회원·주제 연결, 세션 제목, 시작 시각, 상태 |
| `LOOP_MESSAGES` | 세션 대화의 역할·내용·작성 시각 |
| `LOOP_QUESTIONS` | 학습 문제, 정답, 해설 |
| `LOOP_ATTEMPTS` | 제출 답안, 정답 여부, 피드백 |
| `LOOP_PROMPT_EXPERIMENTS` | 회원별 프롬프트 비교 실험 질문 |
| `LOOP_EXPERIMENT_RESULTS` | 실험별 A/B 프롬프트와 응답 |

세부 속성과 E-R Diagram은 [보고서 PDF](docs/report/LOOP_AI_Manager_JAVA기초_기말보고서_2601110299_장세은.pdf)에 수록했습니다. SQL 파일의 출처와 실행 안내는 [SQL 안내](sql/README.md)를 확인해 주세요.

## 실행 방법

### 1. 프로젝트 열기

JDK **17 이상**, Maven, 접속 가능한 Oracle DB가 필요합니다. IntelliJ IDEA에서 저장소를 열고 `pom.xml`을 Maven 프로젝트로 불러옵니다.

```bash
git clone https://github.com/seeun-jang/JavaTermProject.git
cd JavaTermProject
```

### 2. DB와 환경변수 설정

기존 프로젝트 DB를 사용하거나, **빈 Oracle 계정**에서 [sql/JavaTermProject.sql](sql/JavaTermProject.sql)을 SQL Developer의 **스크립트 실행**으로 실행합니다. 기존 테이블이 있는 계정에는 생성 스크립트를 재실행하지 않습니다.

IntelliJ의 `Main` 실행 설정에 아래 환경변수를 지정합니다. 실제 값은 각자의 Oracle 접속 정보를 사용합니다.

| 환경변수 | 의미 |
| :--- | :--- |
| `LOOP_DB_URL` | Oracle JDBC 연결 URL |
| `LOOP_DB_USER` | DB 사용자 계정 |
| `LOOP_DB_PASSWORD` | DB 비밀번호 |

DB 접속 정보는 코드에 작성하지 않습니다. 환경변수 값이 들어간 `.idea/workspace.xml`, `.env`, Oracle 연결 설정 파일도 저장소에 올리지 않습니다.

### 3. 빌드 및 실행

Maven에서 `verify`를 실행한 뒤 IntelliJ에서 **`com.loopai.Main`**을 실행합니다.

```bash
mvn verify
```

처음 사용하는 경우 **주제 등록 → 회원 등록 → 학습 세션 등록** 순서로 데이터를 준비하면 됩니다.

## 검증 결과

2026년 12월 1일 기준 검증 결과입니다.

| 구분 | 결과 |
| :--- | :--- |
| Maven 빌드 | `BUILD SUCCESS` |
| 주제 저장소 검사 | 48개 통과 |
| 주제 Swing 검사 | 20개 통과 |
| 회원·세션 저장소 검사 | 35개 통과 |
| 회원·세션 Swing 검사 | 29개 통과 |
| 실제 Oracle CRUD | 주제·회원·세션 검증 통과 |
| 기존 데이터 보존 | 임시 행 롤백 및 기존 행·8개 테이블 건수 보존 확인 |

**로컬 검사 합계: 132개.** Maven은 소스를 빌드하며, 아래 스크립트가 별도 검사 클래스의 `main` 메서드를 실행합니다. JUnit 자동 실행 결과와 구분합니다.

Windows PowerShell에서 저장소 폴더를 연 뒤 실행합니다.

```powershell
.\Run-Checks.ps1
```

Oracle 연결 환경변수가 설정된 환경에서는 다음 명령으로 임시 행을 이용한 CRUD 검사를 실행할 수 있습니다.

```powershell
.\Run-Checks.ps1 -OracleCrud
.\Run-Checks.ps1 -ManagementCrud
```

검사 행은 마지막에 롤백합니다. Oracle의 자동 증가 번호는 검사 중 소비될 수 있습니다. SQL 내보내기 사본은 구조·관계·생성 순서를 정적으로 검증했으며, 기존 DB에 생성 SQL을 실행하지 않았습니다.

## 프로젝트 구조

```text
JavaTermProject/
├── src/main/java/com/loopai/
│   ├── Main.java                 # Swing 대시보드 실행
│   ├── config/                   # 환경변수를 사용하는 Oracle 연결
│   ├── model/                    # 주제·회원·세션 모델
│   ├── repository/               # JDBC CRUD·트랜잭션
│   ├── security/                 # 비밀번호 해시
│   └── view/                     # 공통 테마와 관리 화면
├── src/test/java/com/loopai/verification/
├── docs/
│   ├── images/                   # 실제 실행 화면
│   └── report/                   # 기말 보고서 PDF
├── sql/
│   ├── JavaTermProject.sql        # 제출용 스키마 SQL
│   └── original/                 # SQL Developer 내보내기 원본
├── Run-Checks.ps1
└── pom.xml
```

## 제출 자료

| 자료 | 바로 보기 |
| :--- | :--- |
| 기말 보고서 PDF | [LOOP AI Manager · JAVA 기초 기말보고서](docs/report/LOOP_AI_Manager_JAVA기초_기말보고서_2601110299_장세은.pdf) |
| SQL 제출 파일 | [JavaTermProject.sql](sql/JavaTermProject.sql) |
| SQL Developer 원본 | [SQLDeveloper_export.sql](sql/original/SQLDeveloper_export.sql) |
| SQL 파일 설명 | [내보내기 출처·보정 사항·검증](sql/README.md) |
| 프로젝트 소스 | [Java 소스 코드](src/main/java/com/loopai) |
