package br.com.balaio.catalog.cache;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import br.com.balaio.catalog.peca.application.CachesCatalogo;
import br.com.balaio.catalog.peca.application.port.out.InvalidarVitrinePort;

@Component
class InvalidacaoCacheCatalogo implements InvalidarVitrinePort {
    private static final Logger LOG = LoggerFactory.getLogger(InvalidacaoCacheCatalogo.class);
    private static final List<String> CACHES = List.of(CachesCatalogo.VITRINE, CachesCatalogo.RELACIONADAS);

    private final CacheManager cacheManager;

    InvalidacaoCacheCatalogo(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @Override
    public void invalidarAposCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            limpar();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                limpar();
            }
        });
    }

    private void limpar() {
        for (String nome : CACHES) {
            var cache = cacheManager.getCache(nome);
            if (cache == null) {
                continue;
            }
            try {
                cache.invalidate();
            } catch (RuntimeException erro) {
                LOG.warn("Falha ao limpar o cache '{}'; as entradas expiram pelo prazo: {}", nome,
                        erro.getClass().getSimpleName());
            }
        }
    }
}
