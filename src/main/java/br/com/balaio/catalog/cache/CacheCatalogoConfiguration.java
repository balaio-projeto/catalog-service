package br.com.balaio.catalog.cache;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;

import br.com.balaio.catalog.peca.application.CachesCatalogo;
import io.lettuce.core.ClientOptions;

@Configuration
@EnableCaching
class CacheCatalogoConfiguration implements CachingConfigurer {
    private static final String PREFIXO_DAS_CHAVES = "balaio:catalog:v1:";
    private static final int TAMANHO_DO_LOTE_DE_LIMPEZA = 1000;

    @Bean
    @ConditionalOnProperty(name = "balaio.catalog.cache.enabled", havingValue = "true")
    CacheManager cacheManager(RedisConnectionFactory conexao,
            @Value("${balaio.catalog.cache.vitrine-ttl:60s}") Duration ttlVitrine,
            @Value("${balaio.catalog.cache.relacionadas-ttl:120s}") Duration ttlRelacionadas) {
        var escritor = RedisCacheWriter.nonLockingRedisCacheWriter(conexao,
                BatchStrategies.scan(TAMANHO_DO_LOTE_DE_LIMPEZA));
        var padrao = RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith(PREFIXO_DAS_CHAVES)
                .disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(
                        RedisSerializer.java(getClass().getClassLoader())));
        return RedisCacheManager.builder(escritor)
                .cacheDefaults(padrao.entryTtl(ttlVitrine))
                .withCacheConfiguration(CachesCatalogo.VITRINE, padrao.entryTtl(ttlVitrine))
                .withCacheConfiguration(CachesCatalogo.RELACIONADAS, padrao.entryTtl(ttlRelacionadas))
                .build();
    }

    @Bean
    @ConditionalOnProperty(name = "balaio.catalog.cache.enabled", havingValue = "false", matchIfMissing = true)
    CacheManager cacheManagerDesligado() {
        return new NoOpCacheManager();
    }

    @Bean
    LettuceClientOptionsBuilderCustomizer rejeitarComandosSemConexao() {
        return builder -> builder.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new TolerarFalhaDoCache();
    }
}
