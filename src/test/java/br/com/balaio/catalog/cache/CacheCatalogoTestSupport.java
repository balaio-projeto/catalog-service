package br.com.balaio.catalog.cache;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import br.com.balaio.catalog.CatalogJwtTestSupport;
import br.com.balaio.catalog.peca.application.port.out.ConsultarArtesaosPort;
import br.com.balaio.catalog.peca.application.port.out.ResolverArtesaoPort;
import br.com.balaio.catalog.peca.persistence.PecasPersistenceAdapter;

abstract class CacheCatalogoTestSupport extends CatalogJwtTestSupport {
    @Autowired TestRestTemplate http;
    @Autowired JdbcTemplate jdbc;
    @Autowired CacheManager cacheManager;
    @MockitoBean ResolverArtesaoPort artesaos;
    @MockitoBean ConsultarArtesaosPort perfis;
    @MockitoSpyBean PecasPersistenceAdapter adaptador;

    @BeforeEach
    void prepararCatalogoVazio() {
        jdbc.update("DELETE FROM limpeza_fotos_storage");
        jdbc.update("DELETE FROM peca_fotos");
        jdbc.update("DELETE FROM pecas");
        when(perfis.listar()).thenReturn(List.of());
        limparCaches();
        clearInvocations(adaptador);
    }

    void limparCaches() {
        for (String nome : cacheManager.getCacheNames()) {
            try {
                cacheManager.getCache(nome).invalidate();
            } catch (RuntimeException ignorada) {
                continue;
            }
        }
    }

    UUID novoArtesao() {
        UUID dono = UUID.randomUUID();
        when(artesaos.resolver(eq(dono), anyString())).thenReturn("artesao-" + dono);
        return dono;
    }

    ResponseEntity<Map> criarPeca(UUID dono, String nome) {
        return requisitar(HttpMethod.POST, "/api/v1/pecas", token(dono, "artesao"), Map.ofEntries(
                Map.entry("nome", nome), Map.entry("tecnica", "Cerâmica & Barro"),
                Map.entry("territorio", "Caruaru"), Map.entry("categoria", "Casa & Mesa"),
                Map.entry("tipo", "Jarras & Vasos"), Map.entry("historia", List.of("História")),
                Map.entry("preco", 120), Map.entry("disponibilidade", "disponivel"),
                Map.entry("situacao", "publicada"), Map.entry("fotos", List.of())));
    }

    ResponseEntity<Map> excluirPeca(UUID dono, String slug) {
        return requisitar(HttpMethod.DELETE, "/api/v1/pecas/" + slug, token(dono, "artesao"), null);
    }

    List<String> slugsDaVitrine(String consulta) {
        var resposta = http.getForEntity("/api/v1/pecas" + consulta, Map.class);
        return slugs(resposta.getBody().get("dados"));
    }

    List<String> slugsRelacionadas(String slug) {
        var resposta = http.getForEntity("/api/v1/pecas/" + slug + "/relacionadas", Map.class);
        return slugs(resposta.getBody().get("dados"));
    }

    private List<String> slugs(Object dados) {
        return ((List<Map<String, Object>>) dados).stream().map(peca -> (String) peca.get("slug")).toList();
    }

    ResponseEntity<Map> requisitar(HttpMethod metodo, String caminho, String jwt, Object corpo) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (jwt != null) {
            headers.setBearerAuth(jwt);
        }
        return http.exchange(caminho, metodo, new HttpEntity<>(corpo, headers), Map.class);
    }
}
