# Java 실행 환경 및 라이브러리 구성 변경 이력

## 1. 작업 배경

GESG 엔진의 결과 데이터를 기존 Oracle DB 테이블뿐 아니라 Parquet 파일로 저장할 수 있도록 기능을 확장.

이 과정에서 다음 세 가지 작업이 함께 진행되었다.

1. Parquet 파일 생성을 위한 Apache Parquet 및 Hadoop 라이브러리 추가
2. OCI Autonomous Database에 Oracle Wallet을 이용한 JDBC 접속 구성
3. Hadoop 라이브러리 추가 과정에서 발생한 SLF4J 및 Log4j 라이브러리 충돌 정리

각 작업의 목적과 변경 사항은 다음과 같다.

---

## 2. Parquet 파일 출력을 위한 라이브러리 추가

### 2.1 추가 목적

확률론 시나리오 산출 결과를 Oracle DB에 직접 저장하는 대신 Parquet 파일로 저장하고, 추후 Oracle External Table을 통해 해당 데이터를 조회할 수 있도록 하기 위한 작업이다.

Parquet은 컬럼 기반 저장 형식으로, 대량의 정형 데이터를 압축하여 저장하고 필요한 컬럼을 선택적으로 읽는 데 적합하다.

Java에서 Parquet 파일을 생성하기 위해 Apache Parquet의 Avro 모듈과 Hadoop 관련 라이브러리를 추가하였다.

### 2.2 Maven 의존성

```xml
<dependency>
    <groupId>org.apache.parquet</groupId>
    <artifactId>parquet-avro</artifactId>
    <version>1.17.1</version>
</dependency>

<dependency>
    <groupId>org.apache.hadoop</groupId>
    <artifactId>hadoop-common</artifactId>
    <version>3.3.0</version>
    <exclusions>
        <!-- SLF4J 구형 Log4j 1.x 바인딩 제거 -->
        <exclusion>
            <groupId>org.slf4j</groupId>
            <artifactId>slf4j-log4j12</artifactId>
        </exclusion>

        <!-- Log4j 1.x 구현체 제거 -->
        <exclusion>
            <groupId>log4j</groupId>
            <artifactId>log4j</artifactId>
        </exclusion>
    </exclusions>
</dependency>
```

### 2.3 각 라이브러리의 역할

| 라이브러리 | 역할 |
|---|---|
| parquet-avro | Avro Schema와 GenericRecord를 이용하여 Parquet 파일 생성 |
| hadoop-common | Parquet 관련 Hadoop 공통 클래스 및 파일 시스템 인터페이스 제공 |

Parquet 파일은 Avro Schema를 정의하고, 엔티티 데이터를 GenericRecord로 변환한 후 ParquetWriter를 통해 기록하는 방식으로 생성한다.

현재 구현에서는 다음과 같이 구성하였다.

- SCE 결과: `E_IR_DCNT_SCE_STO_BIZ`
- RND 결과: `E_IR_PARAM_HW_RND`
- 압축 방식: Snappy
- 출력 경로: `PARQUET_OUT_DIR` 설정값을 사용하며, 미설정 시 `./output/parquet` 사용

참고로 Hadoop 라이브러리는 Parquet 생태계에서 사용하는 공통 구성 요소이지만, 현재 로컬 파일 출력 구현에서는 Hadoop FileSystem을 직접 사용하지 않고 Java NIO 기반 OutputFile을 구현하여 파일을 생성한다.

이를 통해 로컬 파일 생성 시 Hadoop의 Windows 환경 의존성을 줄이고, `winutils.exe` 없이 출력할 수 있도록 구성하였다.

---

## 3. Oracle Wallet 기반 OCI DB 접속 구성

### 3.1 작업 배경

로컬 GESG 엔진은 H2 DB를 사용하였으나, OCI Autonomous Database로 데이터베이스 환경을 전환하기 위해 Oracle JDBC 접속 구성을 추가하였다.

OCI Autonomous Database는 네트워크 보안 설정에 따라 TLS 또는 mTLS 방식으로 접속할 수 있다.

이번 작업에서는 Oracle Wallet을 이용하는 mTLS 접속 방식을 사용하였다.

mTLS는 서버뿐 아니라 클라이언트도 인증서를 통해 자신을 인증하는 방식이다. 따라서 일반적인 JDBC 접속 정보 외에 Wallet에 포함된 인증서 및 키 정보가 필요하다.

### 3.2 Wallet 구성

Oracle Cloud에서 다운로드한 Wallet 파일을 로컬 경로에 배치하였다.

예시:

```text
C:/OCI/Wallet_aaa/
    ├── tnsnames.ora
    ├── sqlnet.ora
    ├── cwallet.sso
    └── ojdbc.properties
```

JDBC 접속 URL은 Wallet 내부의 TNS Alias를 사용하도록 구성하였다.

```java
String url =
    "jdbc:oracle:thin:@aaa_high?TNS_ADMIN=C:/OCI/Wallet_aaa";
```

`TNS_ADMIN`은 `tnsnames.ora` 및 Wallet 관련 설정 파일이 위치한 디렉터리를 지정한다.

Oracle JDBC Thin Driver는 Wallet 기반 접속에 필요한 설정을 읽고, 클라이언트 인증 및 TLS 연결을 수행한다.

### 3.3 JDBC 및 Wallet 관련 라이브러리

Wallet 기반 접속에는 JDBC 드라이버 외에도 Oracle PKI 관련 라이브러리가 필요하다.

| 라이브러리 | 역할 |
|---|---|
| ojdbc11 | Oracle JDBC Thin Driver |
| oraclepki | Oracle Wallet 및 PKI 관련 기능 |
| osdt_core | Oracle 보안 라이브러리의 공통 기능 |
| osdt_cert | 인증서 처리 기능 |

이번 테스트에서는 다음 버전의 라이브러리를 사용하였다.

```text
ojdbc11       23.2.0.0
oraclepki     23.2.0.0
osdt_core     19.3.0.0
osdt_cert     21.21.0.0
```

Oracle Wallet 접속 시에는 JDBC 드라이버뿐 아니라 `oraclepki`, `osdt_core`, `osdt_cert`가 실제 실행 classpath에 포함되어 있어야 한다. (dbeaver와 환경을 동일하게 맞춤)

### 3.4 JDK 11과 JDK 17 접속 테스트

초기에는 JDK 11 환경에서 Wallet을 이용한 JDBC 접속을 시도하였으나 접속에 실패하였다.

반면, JDBC 및 Oracle PKI 관련 라이브러리를 정리한 후 JDK 17로 컴파일하고 실행했을 때 접속에 성공하였다.

확인된 사항은 다음과 같다.

| 구분 | 결과 |
|---|---|
| DB | OCI Autonomous Database |
| DB 버전 | Oracle 19c EE 19.33.0.1.0 |
| 인증 방식 | Oracle Wallet 기반 mTLS |
| Wallet 경로 | `C:/OCI/Wallet_aaa` |
| JDBC 드라이버 | ojdbc11 23.2.0.0 |
| Oracle PKI | oraclepki 23.2.0.0 |
| JDK 11 | 기존 테스트 환경에서 접속 실패 |
| JDK 17 | 컴파일 및 실행 후 접속 성공 |

---

## 4. SLF4J 및 Log4j 라이브러리 충돌 정리

### 4.1 문제 발생 배경

Parquet 및 Hadoop 라이브러리를 추가하면서 Hadoop 의존성에 포함된 로깅 관련 라이브러리가 기존 프로젝트의 로깅 구성과 중복되는 문제가 발생하였다.

기존 프로젝트에서는 Log4j 2 계열을 사용하고 있었으나, Hadoop 의존성을 통해 구형 Log4j 1.x 관련 라이브러리가 함께 유입되었다.

대표적으로 다음 두 라이브러리가 문제의 대상이었다.

- `slf4j-log4j12`: SLF4J 로그 호출을 Log4j 1.x로 전달하는 바인딩
- `log4j:log4j`: Log4j 1.x 구현체

이러한 라이브러리가 기존 로깅 구성과 함께 존재하면 여러 로깅 구현체가 중복되거나 예상하지 못한 구현체가 선택될 수 있다.

### 4.2 처리 방법

Hadoop 의존성에서 구형 로깅 구현체를 제외하였다.

```xml
<dependency>
    <groupId>org.apache.hadoop</groupId>
    <artifactId>hadoop-common</artifactId>
    <version>3.3.0</version>
    <exclusions>
        <exclusion>
            <groupId>org.slf4j</groupId>
            <artifactId>slf4j-log4j12</artifactId>
        </exclusion>

        <exclusion>
            <groupId>log4j</groupId>
            <artifactId>log4j</artifactId>
        </exclusion>
    </exclusions>
</dependency>
```

또한 기존 Log4j 2 환경에서 Log4j 1.x API를 사용하는 코드와의 호환성을 위해 다음 라이브러리를 추가하였다.

```xml
<dependency>
    <groupId>org.apache.logging.log4j</groupId>
    <artifactId>log4j-1.2-api</artifactId>
    <version>2.17.0</version>
</dependency>
```

`log4j-1.2-api`는 Log4j 1.x API 호출을 Log4j 2 구현으로 연결하기 위한 호환성 모듈이다.

즉, 구형 Log4j 1.x 구현체 자체를 다시 사용하는 것이 아니라, 기존 API 호출과 Log4j 2 환경 사이의 호환성을 확보하기 위한 것이다.

### 4.3 변경 목적

| 변경 사항 | 목적 |
|---|---|
| slf4j-log4j12 제외 | 구형 SLF4J-Log4j 1.x 바인딩 제거 |
| log4j:log4j 제외 | Log4j 1.x 구현체 중복 방지 |
| log4j-1.2-api 추가 | Log4j 1.x API와 Log4j 2 간 호환성 확보 |

참고로 `log4j-1.2-api`만으로 Log4j 2의 실제 출력 구현체가 구성되는 것은 아니다. 프로젝트에 이미 설정된 Log4j 2 API/Core 및 SLF4J 연결 구성이 정상적으로 유지되는지 함께 확인해야 한다.

---

## 5. 최종 검증 체크리스트

### Parquet 출력

- [ ] Parquet Avro 및 Hadoop 의존성이 정상적으로 로딩되는지 확인
- [ ] SCE 및 RND Parquet 파일 생성 확인
- [ ] Snappy 압축 적용 확인
- [ ] 동일 기준년월 재실행 시 기존 파일이 정상적으로 덮어써지는지 확인
- [ ] 생성된 Parquet 파일을 Oracle External Table에서 조회할 수 있는지 확인

### Oracle Wallet 접속

- [x] Wallet 파일 및 TNS 설정 확인
- [x] JDK 17 환경에서 JDBC 접속 성공
- [ ] JDK 11 환경에서 동일한 라이브러리 조합으로 재검증
- [ ] JDBC 및 Oracle PKI 라이브러리 버전 일치 여부 확인
- [ ] 실제 실행 JVM과 `TNS_ADMIN` 설정 확인

### 로깅 라이브러리

- [ ] `mvn dependency:tree`로 중복 SLF4J 및 Log4j 구현체 확인
- [ ] 구형 `slf4j-log4j12` 및 `log4j:log4j` 유입 여부 확인
- [ ] Log4j 2 환경에서 Hadoop 및 Parquet 로그가 정상 출력되는지 확인

### Java 버전

- [ ] 개발 환경 JDK 버전 확인
- [ ] Maven 실행 시 사용되는 JDK 버전 확인 (`mvn -version`)
- [ ] 컴파일 대상 Java 버전 확인 (`release`)
- [ ] 운영 환경 JDK 11에서 전체 애플리케이션 실행 검증

---

## 6. 참고 자료

- Oracle, JDBC Thin Connections with a Wallet (mTLS)  
  https://docs.oracle.com/en-us/iaas/autonomous-database-serverless/doc/connect-jdbc-thin-wallet.html

- Oracle, Oracle JDBC Frequently Asked Questions  
  https://www.oracle.com/database/technologies/faq-jdbc.html

- Oracle, JDBC Developer's Guide  
  https://docs.oracle.com/en/database/oracle/oracle-database/26/jjdbc/

- Apache Maven, Guide to Targeting a Java Version  
  https://maven.apache.org/guides/mini/guide-java-target.html

- Apache Parquet  
  https://parquet.apache.org/

- Apache Hadoop  
  https://hadoop.apache.org/