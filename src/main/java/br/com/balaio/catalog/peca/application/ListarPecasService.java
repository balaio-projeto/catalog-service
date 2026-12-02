package br.com.balaio.catalog.peca.application;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import br.com.balaio.catalog.peca.application.port.in.ListarPecasUseCase;
import br.com.balaio.catalog.peca.application.port.out.ConsultarArtesaosPort;
import br.com.balaio.catalog.peca.application.port.out.ConsultarPecasPort;

@Service
@Transactional(readOnly = true)
public class ListarPecasService implements ListarPecasUseCase {
    private static final int TAMANHO_MAXIMO_PAGINA = 100;

    private final ConsultarPecasPort consultarPecas;
    private final ConsultarArtesaosPort consultarArtesaos;

    public ListarPecasService(ConsultarPecasPort consultarPecas, ConsultarArtesaosPort consultarArtesaos) {
        this.consultarPecas = consultarPecas;
        this.consultarArtesaos = consultarArtesaos;
    }

    @Override
    @Cacheable(cacheNames = CachesCatalogo.VITRINE,
            condition = "#filtroSolicitado.q() == null || #filtroSolicitado.q().isBlank()",
            key = "#filtroSolicitado + '|' + #paginaSolicitada + '|' + #tamanhoSolicitado + '|' + #ordenacao")
    public PaginaPecas listar(FiltroCatalogo filtroSolicitado, Integer paginaSolicitada, Integer tamanhoSolicitado,
            OrdenacaoCatalogo ordenacao) {
        validarFaixaDePreco(filtroSolicitado);
        var filtro = comArtesaosDaBusca(filtroSolicitado);
        long total = consultarPecas.contar(filtro);
        int tamanho = resolverTamanho(tamanhoSolicitado, total);
        int totalPaginas = Math.max(1, (int) ((total + tamanho - 1) / tamanho));
        int pagina = Math.min(paginaSolicitada == null ? 1 : Math.max(1, paginaSolicitada), totalPaginas);

        var pecas = consultarPecas.buscar(filtro, pagina - 1, tamanho, ordenacao);
        return new PaginaPecas(pecas, pagina, tamanho, total, totalPaginas);
    }

    private FiltroCatalogo comArtesaosDaBusca(FiltroCatalogo filtro) {
        if (filtro.q() == null || filtro.q().isBlank()) {
            return filtro;
        }
        return filtro.comTermos(TextoBusca.termos(filtro.q(), consultarArtesaos.listar()));
    }

    private void validarFaixaDePreco(FiltroCatalogo filtro) {
        if (filtro.precoMin() != null && filtro.precoMin().signum() < 0)
            throw ErroPecaException.invalido("precoMin", "O preço mínimo não pode ser negativo.");
        if (filtro.precoMax() != null && filtro.precoMax().signum() < 0)
            throw ErroPecaException.invalido("precoMax", "O preço máximo não pode ser negativo.");
        if (filtro.precoMin() != null && filtro.precoMax() != null
                && filtro.precoMin().compareTo(filtro.precoMax()) > 0)
            throw ErroPecaException.invalido("precoMax", "O preço máximo deve ser maior ou igual ao mínimo.");
    }

    private int resolverTamanho(Integer tamanhoSolicitado, long total) {
        if (tamanhoSolicitado == null || tamanhoSolicitado == 0) {
            return (int) Math.max(1, Math.min(TAMANHO_MAXIMO_PAGINA, total));
        }
        return Math.max(1, Math.min(TAMANHO_MAXIMO_PAGINA, tamanhoSolicitado));
    }
}
