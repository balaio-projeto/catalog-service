package br.com.balaio.catalog.peca.domain;

import java.math.BigDecimal;

public record MedidasPeca(BigDecimal alturaCm, BigDecimal larguraCm, BigDecimal profundidadeCm, Integer pesoGramas) {
    public static final MedidasPeca VAZIAS = new MedidasPeca(null, null, null, null);

    public boolean vazias() {
        return alturaCm == null && larguraCm == null && profundidadeCm == null && pesoGramas == null;
    }
}
