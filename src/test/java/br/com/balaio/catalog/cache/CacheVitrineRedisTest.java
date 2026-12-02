package br.com.balaio.catalog.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.testcontainers.containers.GenericContainer;

import br.com.balaio.catalog.peca.application.CachesCatalogo;
import br.com.balaio.catalog.peca.application.port.out.InvalidarVitrinePort;

@EnabledIfEnvironmentVariable(named = "CATALOG_REDIS_TEST", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
class CacheVitrineRedisTest extends CacheCatalogoTestSupport {
    private static GenericContainer<?> redis;

    @DynamicPropertySource
    static void redis(DynamicPropertyRegistry registry) {
        if (redis == null) {
            redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
            redis.start();
        }
        registry.add("balaio.catalog.cache.enabled", () -> "true");
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired PlatformTransactionManager transacoes;
    @Autowired InvalidarVitrinePort vitrine;

    @Test
    void listagemRepetidaVemDoRedisEPublicacaoEExclusaoInvalidamACache() {
        UUID dono = novoArtesao();
        assertThat(criarPeca(dono, "Vaso Um").getStatusCode().value()).isEqualTo(201);

        assertThat(slugsDaVitrine("")).containsExactly("vaso-um");
        verify(adaptador, times(1)).contar(any());

        assertThat(slugsDaVitrine("")).containsExactly("vaso-um");
        assertThat(slugsDaVitrine("")).containsExactly("vaso-um");
        verify(adaptador, times(1)).contar(any());

        assertThat(criarPeca(dono, "Vaso Dois").getStatusCode().value()).isEqualTo(201);
        assertThat(slugsDaVitrine("")).containsExactlyInAnyOrder("vaso-um", "vaso-dois");
        verify(adaptador, times(2)).contar(any());

        assertThat(excluirPeca(dono, "vaso-um").getStatusCode().value()).isEqualTo(204);
        assertThat(slugsDaVitrine("")).containsExactly("vaso-dois");
        verify(adaptador, times(3)).contar(any());
    }

    @Test
    void filtrosDiferentesGeramEntradasDiferentes() {
        UUID dono = novoArtesao();
        criarPeca(dono, "Vaso Um");

        assertThat(slugsDaVitrine("?tecnica=Bordado%20%26%20Renda")).isEmpty();
        assertThat(slugsDaVitrine("")).containsExactly("vaso-um");
        verify(adaptador, times(2)).contar(any());
    }

    @Test
    void buscaPorTextoLivreNaoEntraNoCache() {
        UUID dono = novoArtesao();
        criarPeca(dono, "Vaso Um");

        assertThat(slugsDaVitrine("?q=vaso")).containsExactly("vaso-um");
        assertThat(slugsDaVitrine("?q=vaso")).containsExactly("vaso-um");
        verify(adaptador, times(2)).contar(any());
    }

    @Test
    void pecasRelacionadasVemDoRedisEExclusaoInvalida() {
        UUID dono = novoArtesao();
        criarPeca(dono, "Vaso Um");
        criarPeca(dono, "Vaso Dois");

        assertThat(slugsRelacionadas("vaso-um")).containsExactly("vaso-dois");
        assertThat(slugsRelacionadas("vaso-um")).containsExactly("vaso-dois");
        verify(adaptador, times(1)).buscarRelacionadas(anyString(), anyString(), anyInt());

        excluirPeca(dono, "vaso-dois");
        assertThat(slugsRelacionadas("vaso-um")).isEmpty();
        verify(adaptador, times(2)).buscarRelacionadas(anyString(), anyString(), anyInt());
    }

    @Test
    void invalidacaoSoOcorreDepoisDoCommit() {
        var cache = cacheManager.getCache(CachesCatalogo.VITRINE);
        var transacao = new TransactionTemplate(transacoes);

        cache.put("chave-teste", "valor");
        transacao.executeWithoutResult(status -> {
            vitrine.invalidarAposCommit();
            assertThat(cache.get("chave-teste")).isNotNull();
        });
        assertThat(cache.get("chave-teste")).isNull();

        cache.put("chave-teste", "valor");
        transacao.executeWithoutResult(status -> {
            vitrine.invalidarAposCommit();
            status.setRollbackOnly();
        });
        assertThat(cache.get("chave-teste")).isNotNull();
    }
}
