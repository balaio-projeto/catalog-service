package br.com.balaio.catalog.peca.application;

import java.math.BigDecimal;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DadosPeca(String nome, String tecnica, String territorio, String categoria, String tipo,
        List<String> historia, List<String> materiais, BigDecimal preco, BigDecimal desconto, String disponibilidade, BigDecimal prazoProducaoDias,
        String situacao, List<FotoRecebida> fotos, String inativadoEm, MedidasRecebidas medidas) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FotoRecebida(String id, String nome, String url) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MedidasRecebidas(BigDecimal alturaCm, BigDecimal larguraCm, BigDecimal profundidadeCm,
            BigDecimal pesoGramas) {
    }
}
