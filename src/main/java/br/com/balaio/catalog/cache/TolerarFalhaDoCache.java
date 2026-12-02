package br.com.balaio.catalog.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

class TolerarFalhaDoCache implements CacheErrorHandler {
    private static final Logger LOG = LoggerFactory.getLogger(TolerarFalhaDoCache.class);

    @Override
    public void handleCacheGetError(RuntimeException erro, Cache cache, Object chave) {
        registrar("leitura", cache, erro);
    }

    @Override
    public void handleCachePutError(RuntimeException erro, Cache cache, Object chave, Object valor) {
        registrar("gravação", cache, erro);
    }

    @Override
    public void handleCacheEvictError(RuntimeException erro, Cache cache, Object chave) {
        registrar("remoção", cache, erro);
    }

    @Override
    public void handleCacheClearError(RuntimeException erro, Cache cache) {
        registrar("limpeza", cache, erro);
    }

    private void registrar(String operacao, Cache cache, RuntimeException erro) {
        LOG.warn("Falha de {} no cache '{}'; seguindo sem cache: {}", operacao, cache.getName(),
                erro.getClass().getSimpleName());
    }
}
