plugins {
    `java-library`
    jacoco
}

group = "com.careerform"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Spring AI 버전은 이 모듈이 정하고 쓰는 쪽에 내보낸다. 버전을 올릴 때는 여기만 고친다.
    api(platform("org.springframework.ai:spring-ai-bom:2.0.0"))
    // Spring Boot 버전은 이 모듈을 쓰는 서비스가 정한다. 여기서는 빌드와 테스트에만 쓰고 내보내지 않는다.
    val springBootBom = platform("org.springframework.boot:spring-boot-dependencies:4.1.0")
    compileOnly(springBootBom)
    annotationProcessor(springBootBom)
    testImplementation(springBootBom)
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    api("tools.jackson.core:jackson-databind")
    api("org.springframework.ai:spring-ai-client-chat")
    api("org.springframework.ai:spring-ai-openai")
    api("io.micrometer:micrometer-core")
    api("com.github.ben-manes.caffeine:caffeine")
    implementation("org.slf4j:slf4j-api")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.ai:spring-ai-starter-model-openai")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

jacoco {
    toolVersion = "0.8.15"
}

tasks.test {
    finalizedBy(tasks.jacocoTestReport)
}

// JEV·OpenAI 클라이언트를 앱의 추적·지표 구현과 함께 검증하는 통합 테스트는 앱에 있다.
// 모듈 커버리지는 모듈 테스트와 앱 테스트가 이 모듈 코드를 실행한 기록을 합쳐 잰다.
val appTest = rootProject.tasks.named<Test>("test")

tasks.jacocoTestReport {
    dependsOn(tasks.test, appTest)
    executionData(tasks.test.get(), appTest.get())
    reports {
        xml.required = true
        html.required = true
        csv.required = false
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.jacocoTestReport)
    executionData(tasks.test.get(), appTest.get())
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestReport, tasks.jacocoTestCoverageVerification)
}
