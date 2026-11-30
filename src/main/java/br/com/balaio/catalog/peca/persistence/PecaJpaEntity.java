package br.com.balaio.catalog.peca.persistence;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.ArrayList;

import org.hibernate.annotations.Formula;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import br.com.balaio.catalog.peca.domain.MedidasPeca;
import br.com.balaio.catalog.peca.domain.Peca;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "pecas")
public class PecaJpaEntity {
    @Id
    @Column(name = "slug", length = 160)
    private String slug;

    @Column(nullable = false, length = 240)
    private String nome;

    @Column(nullable = false, length = 160)
    private String artesao;

    @Column(nullable = false, length = 160)
    private String territorio;

    @Column(nullable = false, length = 160)
    private String tecnica;

    @Column(nullable = false, length = 160)
    private String categoria;

    @Column(nullable = false, length = 160)
    private String tipo;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal preco;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal desconto;

    @Column(nullable = false, length = 32)
    private String disponibilidade;

    @Column(name = "prazo_producao_dias")
    private Integer prazoProducaoDias;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "text[]")
    private String[] historia;

    @Column(nullable = false, length = 500)
    private String imagem;

    @Column(precision = 3, scale = 2)
    private BigDecimal avaliacao;

    @Column(name = "total_avaliacoes")
    private Integer totalAvaliacoes;

    @Column(nullable = false, length = 32)
    private String situacao;

    @Column(name = "inativado_em")
    private OffsetDateTime inativadoEm;

    @Column(name = "ordem_catalogo", nullable = false)
    private Integer ordemCatalogo;

    @Column(name = "texto_busca", nullable = false, columnDefinition = "text")
    private String textoBusca;

    @Column(name = "proprietario_id")
    private UUID proprietarioId;

    @Column(name = "criada_em")
    private OffsetDateTime criadaEm;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> materiais = new ArrayList<>();

    @Column(nullable = false)
    private boolean autentica;

    @Column(name = "altura_cm", precision = 6, scale = 2)
    private BigDecimal alturaCm;

    @Column(name = "largura_cm", precision = 6, scale = 2)
    private BigDecimal larguraCm;

    @Column(name = "profundidade_cm", precision = 6, scale = 2)
    private BigDecimal profundidadeCm;

    @Column(name = "peso_gramas")
    private Integer pesoGramas;

    @Formula("round(preco * (1 - desconto / 100.0), 2)")
    private BigDecimal precoComDesconto;

    protected PecaJpaEntity() {
    }

    public static PecaJpaEntity fromDomain(Peca peca) {
        var entity = new PecaJpaEntity();
        entity.slug = peca.slug();
        entity.nome = peca.nome();
        entity.artesao = peca.artesao();
        entity.territorio = peca.territorio();
        entity.tecnica = peca.tecnica();
        entity.categoria = peca.categoria();
        entity.tipo = peca.tipo();
        entity.preco = peca.preco();
        entity.desconto = peca.desconto() == null ? BigDecimal.ZERO : peca.desconto();
        entity.disponibilidade = peca.disponibilidade();
        entity.prazoProducaoDias = peca.prazoProducaoDias();
        entity.historia = peca.historia().toArray(String[]::new);
        entity.imagem = peca.imagem();
        entity.avaliacao = peca.avaliacao();
        entity.totalAvaliacoes = peca.totalAvaliacoes();
        entity.situacao = peca.situacao();
        entity.inativadoEm = peca.inativadoEm();
        entity.ordemCatalogo = peca.ordemCatalogo();
        entity.proprietarioId = peca.proprietarioId();
        entity.criadaEm = peca.criadaEm();
        entity.materiais = peca.materiais();
        entity.autentica = peca.autentica();
        entity.alturaCm = peca.medidas().alturaCm();
        entity.larguraCm = peca.medidas().larguraCm();
        entity.profundidadeCm = peca.medidas().profundidadeCm();
        entity.pesoGramas = peca.medidas().pesoGramas();
        entity.textoBusca = normalizarTexto(String.join(" ", peca.nome(), peca.artesao(), peca.territorio(),
                peca.tecnica(), peca.categoria(), peca.tipo(), String.join(" ", peca.historia())));
        return entity;
    }

    public Peca toDomain() {
        return new Peca(slug, nome, artesao, territorio, tecnica, categoria, tipo, preco, desconto,
                disponibilidade, prazoProducaoDias, historia == null ? List.of() : Arrays.asList(historia.clone()),
                imagem, avaliacao, totalAvaliacoes, situacao, inativadoEm, ordemCatalogo,
                proprietarioId, criadaEm, List.of(), materiais, autentica,
                new MedidasPeca(alturaCm, larguraCm, profundidadeCm, pesoGramas));
    }

    private static String normalizarTexto(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
    }
}
