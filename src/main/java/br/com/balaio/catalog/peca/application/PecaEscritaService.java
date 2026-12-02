package br.com.balaio.catalog.peca.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.balaio.catalog.peca.application.port.out.GerenciarPecasPort;
import br.com.balaio.catalog.peca.application.port.out.ResolverArtesaoPort;
import br.com.balaio.catalog.peca.application.port.in.CriarPecaUseCase;
import br.com.balaio.catalog.peca.application.port.in.AtualizarPecaUseCase;
import br.com.balaio.catalog.peca.domain.FotoPeca;
import br.com.balaio.catalog.peca.domain.MedidasPeca;
import br.com.balaio.catalog.peca.domain.Peca;
import br.com.balaio.catalog.peca.application.port.out.ConsultarReferenciasPort;

@Service
public class PecaEscritaService implements CriarPecaUseCase, AtualizarPecaUseCase {
    private static final Pattern DATA_URI = Pattern.compile("^data:image/(jpeg|png|webp);base64,([A-Za-z0-9+/]+={0,2})$");
    private static final Pattern URL_FOTO = Pattern.compile("^/api/v1/arquivos/pecas/[0-9a-f-]{36}\\.(jpg|png|webp)$");
    private static final BigDecimal DESCONTO_MAXIMO = new BigDecimal("90");
    private static final BigDecimal CEM = new BigDecimal("100");
    private static final BigDecimal MENOR_PRECO_PUBLICADO = new BigDecimal("0.01");
    private static final BigDecimal MEDIDA_MINIMA_CM = new BigDecimal("0.1");
    private static final BigDecimal MEDIDA_MAXIMA_CM = new BigDecimal("500");
    private static final BigDecimal PESO_MINIMO_GRAMAS = BigDecimal.ONE;
    private static final BigDecimal PESO_MAXIMO_GRAMAS = new BigDecimal("100000");
    private final GerenciarPecasPort pecas;
    private final ResolverArtesaoPort artesaos;
    private final ConsultarReferenciasPort referencias;

    public PecaEscritaService(GerenciarPecasPort pecas, ResolverArtesaoPort artesaos,
            ConsultarReferenciasPort referencias) {
        this.pecas = pecas;
        this.artesaos = artesaos;
        this.referencias = referencias;
    }

    @Transactional
    @Override
    public Peca criar(DadosPeca dados, UUID contaId, String token) {
        var valido = validar(dados);
        String artesao = artesaos.resolver(contaId, token);
        pecas.bloquearCriacao();
        String base = slugificar(valido.nome());
        String slug = base;
        int sufixo = 2;
        while (pecas.existe(slug)) slug = base + "-" + sufixo++;
        var fotos = prepararFotos(valido.fotos(), List.of());
        int ordem = pecas.proximaOrdem();
        var ciclo = new Ciclo(OffsetDateTime.now(ZoneOffset.UTC), null, ordem);
        var avaliacoes = new Avaliacoes(null, null);
        var peca = montar(slug, artesao, contaId, valido, fotos, ciclo, avaliacoes);
        return pecas.salvar(peca, fotos);
    }

    @Transactional
    @Override
    public Peca atualizar(String slug, DadosPeca alteracoes, UUID contaId) {
        pecas.bloquearPeca(slug);
        var atual = pecas.obter(slug).orElseThrow(this::naoEncontrado);
        exigirProprietario(atual, contaId);
        if (atual.inativadoEm() != null || pecas.possuiReservaAtiva(slug))
            throw new ErroPecaException(409, "PECA_INDISPONIVEL", null, "Esta peça não pode ser editada agora porque está reservada ou inativa.");
        if (alteracoes == null)
            alteracoes = new DadosPeca(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        if (alteracoes.inativadoEm() != null)
            throw ErroPecaException.invalido("inativadoEm", "Este campo não pode ser alterado.");
        var dados = validar(new DadosPeca(
                escolher(alteracoes.nome(), atual.nome()),
                escolher(alteracoes.tecnica(), atual.tecnica()),
                escolher(alteracoes.territorio(), atual.territorio()),
                escolher(alteracoes.categoria(), atual.categoria()),
                escolher(alteracoes.tipo(), atual.tipo()),
                escolher(alteracoes.historia(), atual.historia()),
                escolher(alteracoes.materiais(), atual.materiais()),
                escolher(alteracoes.preco(), atual.preco()),
                escolher(alteracoes.desconto(), atual.desconto()),
                escolher(alteracoes.disponibilidade(), atual.disponibilidade()),
                alteracoes.prazoProducaoDias() != null ? alteracoes.prazoProducaoDias()
                        : alteracoes.disponibilidade() != null && !alteracoes.disponibilidade().equals("encomenda")
                                ? null : atual.prazoProducaoDias() == null
                                        ? null : BigDecimal.valueOf(atual.prazoProducaoDias()),
                escolher(alteracoes.situacao(), atual.situacao()),
                alteracoes.fotos(), null,
                alteracoes.medidas() != null ? alteracoes.medidas() : recebidas(atual.medidas())));
        var fotos = dados.fotos() == null ? null : prepararFotos(dados.fotos(), atual.fotos());
        var ciclo = new Ciclo(atual.criadaEm(), atual.inativadoEm(), atual.ordemCatalogo());
        var avaliacoes = new Avaliacoes(atual.avaliacao(), atual.totalAvaliacoes());
        var peca = montar(slug, atual.artesao(), contaId, dados,
                fotos == null ? atual.fotos().stream().map(f -> new GerenciarPecasPort.FotoGravacao(f, null, null)).toList() : fotos,
                ciclo, avaliacoes);
        return pecas.salvar(peca, fotos);
    }

    @Transactional
    @Override
    public Peca inativar(String slug, UUID contaId) {
        pecas.bloquearPeca(slug);
        var atual = pecas.obter(slug).orElseThrow(this::naoEncontrado);
        exigirProprietario(atual, contaId);
        if (pecas.possuiReservaAtiva(slug))
            throw new ErroPecaException(409, "PECA_INDISPONIVEL", null, "Esta peça está reservada ou já foi vendida e não pode ser excluída.");
        if (atual.inativadoEm() != null) return atual;
        return pecas.salvar(comInativacao(atual, OffsetDateTime.now(ZoneOffset.UTC)), null);
    }

    @Transactional
    @Override
    public Peca reativar(String slug, UUID contaId) {
        pecas.bloquearPeca(slug);
        var atual = pecas.obter(slug).orElseThrow(this::naoEncontrado);
        exigirProprietario(atual, contaId);
        if (pecas.possuiReservaAtiva(slug))
            throw new ErroPecaException(409, "PECA_INDISPONIVEL", null, "Esta peça está reservada ou já foi vendida e não pode ser reativada.");
        if (atual.inativadoEm() == null) return atual;
        return pecas.salvar(comInativacao(atual, null), null);
    }

    private Peca comInativacao(Peca atual, OffsetDateTime inativadoEm) {
        return new Peca(atual.slug(), atual.nome(), atual.artesao(), atual.territorio(), atual.tecnica(),
                atual.categoria(), atual.tipo(), atual.preco(), atual.desconto(), atual.disponibilidade(),
                atual.prazoProducaoDias(), atual.historia(), atual.imagem(), atual.avaliacao(),
                atual.totalAvaliacoes(), atual.situacao(), inativadoEm,
                atual.ordemCatalogo(), atual.proprietarioId(), atual.criadaEm(), atual.fotos(),
                atual.materiais(), atual.autentica(), atual.medidas());
    }

    private void exigirProprietario(Peca peca, UUID contaId) {
        if (contaId == null || !contaId.equals(peca.proprietarioId())) throw naoEncontrado();
    }

    private <T> T escolher(T recebido, T atual) { return recebido == null ? atual : recebido; }

    private record Avaliacoes(BigDecimal media, Integer total) {}

    private record Ciclo(OffsetDateTime criadaEm, OffsetDateTime inativadoEm, int ordem) {}

    private Peca montar(String slug, String artesao, UUID dono, DadosPeca dados,
            List<GerenciarPecasPort.FotoGravacao> fotos, Ciclo ciclo, Avaliacoes avaliacoes) {
        var metadados = fotos.stream().map(GerenciarPecasPort.FotoGravacao::foto).toList();
        String imagem = metadados.isEmpty() ? "/fotos/ImagemBase.webp" : metadados.getFirst().url();
        return new Peca(slug, dados.nome(), artesao, dados.territorio(), dados.tecnica(), dados.categoria(),
                dados.tipo(), dados.preco(), dados.desconto(), dados.disponibilidade(),
                dados.prazoProducaoDias() == null ? null : dados.prazoProducaoDias().intValueExact(),
                dados.historia(), imagem, avaliacoes.media(), avaliacoes.total(), dados.situacao(),
                ciclo.inativadoEm(), ciclo.ordem(), dono, ciclo.criadaEm(), metadados,
                dados.materiais(), autentica(dados.tecnica(), dados.materiais(), dados.historia()),
                medidas(dados.medidas()));
    }

    private static DadosPeca.MedidasRecebidas recebidas(MedidasPeca medidas) {
        return new DadosPeca.MedidasRecebidas(medidas.alturaCm(), medidas.larguraCm(), medidas.profundidadeCm(),
                medidas.pesoGramas() == null ? null : BigDecimal.valueOf(medidas.pesoGramas()));
    }

    private static MedidasPeca medidas(DadosPeca.MedidasRecebidas recebidas) {
        if (recebidas == null) return MedidasPeca.VAZIAS;
        return new MedidasPeca(recebidas.alturaCm(), recebidas.larguraCm(), recebidas.profundidadeCm(),
                recebidas.pesoGramas() == null ? null : recebidas.pesoGramas().intValueExact());
    }

    static DadosPeca.MedidasRecebidas validarMedidas(DadosPeca.MedidasRecebidas medidas) {
        if (medidas == null) return null;
        var altura = validarMedida(medidas.alturaCm(), "alturaCm", "a altura");
        var largura = validarMedida(medidas.larguraCm(), "larguraCm", "a largura");
        var profundidade = validarMedida(medidas.profundidadeCm(), "profundidadeCm", "a profundidade ou o comprimento");
        BigDecimal peso = medidas.pesoGramas();
        if (peso != null && (peso.stripTrailingZeros().scale() > 0
                || peso.compareTo(PESO_MINIMO_GRAMAS) < 0 || peso.compareTo(PESO_MAXIMO_GRAMAS) > 0))
            throw ErroPecaException.invalido("pesoGramas", "Informe o peso em gramas, número inteiro entre 1 e 100.000.");
        return new DadosPeca.MedidasRecebidas(altura, largura, profundidade,
                peso == null ? null : peso.stripTrailingZeros().setScale(0));
    }

    private static BigDecimal validarMedida(BigDecimal valor, String campo, String descricao) {
        if (valor == null) return null;
        if (valor.stripTrailingZeros().scale() > 2 || valor.compareTo(MEDIDA_MINIMA_CM) < 0
                || valor.compareTo(MEDIDA_MAXIMA_CM) > 0)
            throw ErroPecaException.invalido(campo, "Informe " + descricao + " em centímetros, entre 0,1 e 500, com até 2 casas decimais.");
        return valor.setScale(2, RoundingMode.UNNECESSARY);
    }

    private boolean autentica(String tecnica, List<String> materiais, List<String> historia) {
        return tecnica != null && !tecnica.isBlank()
                && materiais != null && materiais.stream().anyMatch(m -> m != null && !m.isBlank())
                && historia != null && historia.stream().anyMatch(h -> h != null && !h.isBlank());
    }

    private DadosPeca validar(DadosPeca entrada) {
        if (entrada == null) throw ErroPecaException.invalido(null, "Confira os dados da peça e tente novamente.");
        String nome = validarNome(entrada.nome());
        validarReferencias(entrada);
        var historia = validarHistoria(entrada.historia());
        var materiais = validarMateriais(entrada.materiais());
        String situacao = validarSituacao(entrada.situacao());
        BigDecimal preco = validarPreco(entrada.preco(), situacao);
        BigDecimal desconto = validarDesconto(entrada.desconto(), preco, situacao);
        String disponibilidade = validarDisponibilidade(entrada.disponibilidade());
        BigDecimal prazo = validarPrazo(entrada.prazoProducaoDias(), situacao, disponibilidade);
        return new DadosPeca(nome, entrada.tecnica(), entrada.territorio(), entrada.categoria(), entrada.tipo(),
                historia, materiais, preco, desconto, disponibilidade, prazo, situacao, entrada.fotos(), null,
                validarMedidas(entrada.medidas()));
    }

    private String validarNome(String recebido) {
        String nome = recebido == null ? "" : recebido.strip();
        if (nome.isEmpty() || nome.length() > 120)
            throw ErroPecaException.invalido("nome", "Informe um nome de até 120 caracteres.");
        return nome;
    }

    private void validarReferencias(DadosPeca entrada) {
        var valores = referencias.consultar();
        referencia(entrada.tecnica(), valores.tecnicas(), "tecnica");
        referencia(entrada.territorio(), valores.territorios(), "territorio");
        referencia(entrada.categoria(), valores.categorias(), "categoria");
        referencia(entrada.tipo(), valores.tipos(), "tipo");
    }

    private List<String> validarHistoria(List<String> recebida) {
        var historia = recebida == null ? List.<String>of() : recebida;
        if (historia.stream().anyMatch(t -> t == null) || String.join("\n", historia).length() > 4000)
            throw ErroPecaException.invalido("historia", "A história da peça deve ter até 4.000 caracteres.");
        return historia;
    }

    private List<String> validarMateriais(List<String> recebidos) {
        var materiais = recebidos == null ? List.<String>of()
                : recebidos.stream().map(m -> m == null ? null : m.strip()).toList();
        if (materiais.size() > 50 || materiais.stream().anyMatch(m -> m == null || m.isEmpty() || m.length() > 120)
                || materiais.stream().filter(m -> m != null).distinct().count() != materiais.size())
            throw ErroPecaException.invalido("materiais", "Informe até 50 materiais válidos, sem repetição e com até 120 caracteres.");
        return materiais;
    }

    private String validarSituacao(String recebida) {
        String situacao = recebida == null ? "publicada" : recebida;
        if (!Set.of("rascunho", "publicada").contains(situacao))
            throw ErroPecaException.invalido("situacao", "Escolha se a peça será salva como rascunho ou publicada.");
        return situacao;
    }

    private BigDecimal validarPreco(BigDecimal recebido, String situacao) {
        BigDecimal preco = recebido == null ? BigDecimal.ZERO : recebido;
        if (preco.compareTo(BigDecimal.ZERO) < 0 || preco.compareTo(new BigDecimal("1000000")) > 0
                || preco.stripTrailingZeros().scale() > 2
                || (situacao.equals("publicada") && preco.signum() == 0))
            throw ErroPecaException.invalido("preco", "Informe um preço de até R$ 1.000.000,00, com até 2 casas decimais. Para publicar, o preço precisa ser maior que zero.");
        return preco;
    }

    private String validarDisponibilidade(String recebida) {
        String disponibilidade = recebida == null ? "disponivel" : recebida;
        if (!Set.of("disponivel", "unica", "encomenda").contains(disponibilidade))
            throw ErroPecaException.invalido("disponibilidade", "Escolha uma disponibilidade válida para a peça.");
        return disponibilidade;
    }

    private BigDecimal validarPrazo(BigDecimal prazo, String situacao, String disponibilidade) {
        if ((prazo != null && (prazo.stripTrailingZeros().scale() > 0
                || prazo.compareTo(BigDecimal.ONE) < 0 || prazo.compareTo(new BigDecimal("120")) > 0))
                || (situacao.equals("publicada") && disponibilidade.equals("encomenda") && prazo == null))
            throw ErroPecaException.invalido("prazoProducaoDias", "Informe um prazo de produção entre 1 e 120 dias.");
        return prazo;
    }

    private BigDecimal validarDesconto(BigDecimal recebido, BigDecimal preco, String situacao) {
        BigDecimal desconto = recebido == null ? BigDecimal.ZERO : recebido;
        if (desconto.signum() < 0 || desconto.compareTo(DESCONTO_MAXIMO) > 0 || desconto.stripTrailingZeros().scale() > 2)
            throw ErroPecaException.invalido("desconto", "Informe um desconto entre 0 e 90%, com até 2 casas decimais.");
        if (situacao.equals("publicada") && precoComDesconto(preco, desconto).compareTo(MENOR_PRECO_PUBLICADO) < 0)
            throw ErroPecaException.invalido("desconto", "O preço com desconto precisa ser de pelo menos R$ 0,01.");
        return desconto;
    }

    private BigDecimal precoComDesconto(BigDecimal preco, BigDecimal desconto) {
        return preco.multiply(CEM.subtract(desconto)).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    private void referencia(String valor, List<String> valores, String campo) {
        if (valor == null || !valores.contains(valor)) throw ErroPecaException.invalido(campo, "Escolha " + rotuloReferencia(campo) + " na lista.");
    }

    private static String rotuloReferencia(String campo) {
        return switch (campo) {
            case "tecnica" -> "a técnica";
            case "territorio" -> "o território";
            case "categoria" -> "a categoria";
            case "tipo" -> "o tipo de peça";
            default -> "uma opção válida";
        };
    }

    private List<GerenciarPecasPort.FotoGravacao> prepararFotos(List<DadosPeca.FotoRecebida> recebidas,
            List<FotoPeca> anteriores) {
        if (recebidas == null) recebidas = List.of();
        if (recebidas.size() > 5) throw ErroPecaException.invalido("fotos", "Envie no máximo 5 fotos.");
        var ids = new HashSet<String>();
        var resultado = new ArrayList<GerenciarPecasPort.FotoGravacao>();
        int ordem = 0;
        for (var foto : recebidas) {
            if (foto == null || foto.id() == null || foto.id().isBlank() || foto.id().length() > 160
                    || !ids.add(foto.id()) || foto.url() == null)
                throw ErroPecaException.invalido("fotos", "Não foi possível ler as fotos enviadas. Envie arquivos JPG, PNG ou WebP de até 5 MB.");
            String nome = foto.nome() == null ? "" : foto.nome().strip();
            if (nome.length() > 200) nome = nome.substring(0, 200);
            var matcher = DATA_URI.matcher(foto.url());
            String url;
            String formato = null;
            byte[] bytes = null;
            if (matcher.matches()) {
                formato = matcher.group(1);
                try { bytes = Base64.getDecoder().decode(matcher.group(2)); }
                catch (IllegalArgumentException exception) { throw ErroPecaException.invalido("fotos", "Não foi possível ler uma das fotos. Envie novamente em JPG, PNG ou WebP."); }
                if (bytes.length == 0 || bytes.length > 5 * 1024 * 1024 || !assinaturaValida(formato, bytes))
                    throw ErroPecaException.invalido("fotos", "Cada foto deve ser JPG, PNG ou WebP de até 5 MB.");
                String extensao = formato.equals("jpeg") ? "jpg" : formato;
                url = "/api/v1/arquivos/pecas/" + UUID.randomUUID() + "." + extensao;
            } else {
                var anterior = anteriores.stream().filter(a -> a.id().equals(foto.id()) && a.url().equals(foto.url())).findFirst();
                if (anterior.isEmpty() || !URL_FOTO.matcher(foto.url()).matches())
                    throw ErroPecaException.invalido("fotos", "Uma das fotos atuais não foi encontrada. Atualize a página e tente novamente.");
                url = foto.url();
            }
            resultado.add(new GerenciarPecasPort.FotoGravacao(new FotoPeca(foto.id(), nome, url, ordem++), formato, bytes));
        }
        return resultado;
    }

    private boolean assinaturaValida(String formato, byte[] bytes) {
        if (formato.equals("jpeg")) return bytes.length > 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216 && (bytes[2] & 255) == 255;
        if (formato.equals("png")) return bytes.length > 8 && (bytes[0] & 255) == 137 && bytes[1] == 80 && bytes[2] == 78 && bytes[3] == 71;
        return bytes.length > 12 && bytes[0] == 82 && bytes[1] == 73 && bytes[2] == 70 && bytes[3] == 70
                && bytes[8] == 87 && bytes[9] == 69 && bytes[10] == 66 && bytes[11] == 80;
    }

    private String slugificar(String nome) {
        String base = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        base = base.length() > 60 ? base.substring(0, 60).replaceAll("-$", "") : base;
        return base.isEmpty() ? "peca" : base;
    }

    private ErroPecaException naoEncontrado() {
        return new ErroPecaException(404, "RECURSO_NAO_ENCONTRADO", null, "Não encontramos esta peça. Ela pode ter sido removida ou não estar mais disponível.");
    }
}
