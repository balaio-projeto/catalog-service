package br.com.balaio.catalog.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
class CacheVitrineSemRedisTest extends CacheCatalogoTestSupport {
    private static final Duration LIMITE_POR_REQUISICAO = Duration.ofSeconds(3);

    @DynamicPropertySource
    static void redisInalcancavel(DynamicPropertyRegistry registry) {
        registry.add("balaio.catalog.cache.enabled", () -> "true");
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> "1");
    }

    @Test
    void vitrineRelacionadasEEscritaContinuamFuncionandoComRedisForaDoAr() {
        UUID dono = novoArtesao();

        assertThat(medir(() -> criarPeca(dono, "Vaso Um").getStatusCode().value())).isEqualTo(201);
        assertThat(criarPeca(dono, "Vaso Dois").getStatusCode().value()).isEqualTo(201);

        assertThat(medir(() -> slugsDaVitrine(""))).containsExactlyInAnyOrder("vaso-um", "vaso-dois");
        assertThat(medir(() -> slugsRelacionadas("vaso-um"))).containsExactly("vaso-dois");
        assertThat(medir(() -> excluirPeca(dono, "vaso-dois").getStatusCode().value())).isEqualTo(204);
        assertThat(medir(() -> slugsDaVitrine(""))).containsExactly("vaso-um");
    }

    private <T> T medir(java.util.function.Supplier<T> chamada) {
        long inicio = System.nanoTime();
        T resultado = chamada.get();
        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(LIMITE_POR_REQUISICAO);
        return resultado;
    }
}
