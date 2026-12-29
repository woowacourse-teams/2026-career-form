package com.careerform.formanalysis.golden;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.ApplicationContext;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공급자(JEV·OpenAI)로 나가는 요청 본문을 패키지 재배치 전 코드(develop)에서 뽑아 둔 정답과 비교한다.
 * 클래스 위치가 바뀌어도 같은 소스로 양쪽에서 돌 수 있게, 바뀐 타입은 이름으로 찾는다.
 * 정답을 다시 뽑을 때만 환경변수 {@code GOLDEN_WRITE=true}로 실행한다.
 */
final class ProviderRequestGolden {

    static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Path ROOT = Path.of("src/test/resources/formanalysis/provider-golden");

    private ProviderRequestGolden() {
    }

    static String request(String name) throws Exception {
        return Files.readString(ROOT.resolve("requests").resolve(name + ".json"), StandardCharsets.UTF_8);
    }

    static void verify(String name, List<String> bodies) throws Exception {
        Path expected = ROOT.resolve("expected").resolve(name + ".json");
        if ("true".equals(System.getenv("GOLDEN_WRITE"))) {
            List<JsonNode> actual = new ArrayList<>();
            for (String body : bodies) {
                actual.add(JSON.readTree(body));
            }
            Files.createDirectories(expected.getParent());
            Files.writeString(expected, JSON.writerWithDefaultPrettyPrinter().writeValueAsString(actual) + "\n");
            return;
        }
        List<String> actual = new ArrayList<>();
        for (String body : bodies) {
            actual.add(canonical(JSON.readTree(body)));
        }
        List<String> golden = new ArrayList<>();
        for (JsonNode body : JSON.readTree(Files.readString(expected))) {
            golden.add(canonical(body));
        }
        assertThat(actual).as("공급자 요청 본문 %s", name).isNotEmpty();
        assertThat(actual).containsExactlyInAnyOrderElementsOf(golden);
    }

    /** 객체 키 순서만 무시한 비교용 문자열. JEV 선택지 맵은 실행마다 키 순서가 달라질 수 있다. 배열 순서는 그대로 본다. */
    private static String canonical(JsonNode node) {
        if (node.isObject()) {
            List<String> names = new ArrayList<>(node.propertyNames());
            names.sort(Comparator.naturalOrder());
            StringBuilder out = new StringBuilder("{");
            for (String key : names) {
                out.append(JSON.valueToTree(key).toString()).append(':').append(canonical(node.get(key))).append(',');
            }
            return out.append('}').toString();
        }
        if (node.isArray()) {
            StringBuilder out = new StringBuilder("[");
            for (JsonNode element : node) {
                out.append(canonical(element)).append(',');
            }
            return out.append(']').toString();
        }
        return node.toString();
    }

    static Object bean(ApplicationContext context, String simpleName) {
        for (String name : context.getBeanDefinitionNames()) {
            Class<?> type = context.getType(name);
            if (type != null && type.getSimpleName().equals(simpleName)) {
                return context.getBean(name);
            }
        }
        throw new IllegalStateException("빈을 찾지 못했습니다: " + simpleName);
    }

    static void replaceField(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

    /** 정책 없음, DNS 근거 없음을 돌려주는 대역을 기본 빈으로 등록한다. 두 코드의 패키지 이름을 모두 시도한다. */
    static BeanDefinitionRegistryPostProcessor noPolicyNoDns() {
        return new BeanDefinitionRegistryPostProcessor() {
            @Override
            public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) {
                register(registry, "goldenNoPolicy", type(
                    "com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider",
                    "com.careerform.formanalysis.application.port.policy.CompanyFormPolicyProvider"));
                register(registry, "goldenNoDns", type(
                    "com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence",
                    "com.careerform.formanalysis.application.port.routing.GreetingDomainEvidence"));
            }
        };
    }

    private static Class<?> type(String... names) {
        for (String name : names) {
            try {
                return Class.forName(name);
            } catch (ClassNotFoundException ignored) {
                continue;
            }
        }
        throw new IllegalStateException("타입을 찾지 못했습니다");
    }

    private static <T> void register(BeanDefinitionRegistry registry, String name, Class<T> type) {
        RootBeanDefinition definition = new RootBeanDefinition(type, () -> type.cast(Proxy.newProxyInstance(
            type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> answer(method))));
        definition.setPrimary(true);
        registry.registerBeanDefinition(name, definition);
    }

    private static Object answer(Method method) throws Exception {
        Class<?> returned = method.getReturnType();
        if (returned.isEnum()) {
            return enumConstant(returned);
        }
        if (method.getDeclaringClass() == Object.class) {
            return null;
        }
        Class<?> owner = method.getDeclaringClass();
        return Class.forName(owner.getName() + "$NotRegistered").getDeclaredConstructor().newInstance();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumConstant(Class<?> type) {
        return Enum.valueOf((Class) type, "NO_POSITIVE_EVIDENCE");
    }
}
