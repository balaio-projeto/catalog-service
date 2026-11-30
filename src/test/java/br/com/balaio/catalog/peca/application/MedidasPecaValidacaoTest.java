package br.com.balaio.catalog.peca.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class MedidasPecaValidacaoTest {
    @Test
    void semMedidasContinuaSemMedidas() {
        assertThat(PecaEscritaService.validarMedidas(null)).isNull();
        assertThat(PecaEscritaService.validarMedidas(medidas(null, null, null, null)))
                .isEqualTo(medidas(null, null, null, null));
    }

    @Test
    void aceitaMedidasDecimaisEPesoInteiroNosLimites() {
        var validas = PecaEscritaService.validarMedidas(medidas("20", "15.5", "0.1", "850"));

        assertThat(validas.alturaCm()).isEqualByComparingTo("20");
        assertThat(validas.larguraCm()).isEqualByComparingTo("15.5");
        assertThat(validas.profundidadeCm()).isEqualByComparingTo("0.1");
        assertThat(validas.pesoGramas()).isEqualByComparingTo("850");
        assertThat(PecaEscritaService.validarMedidas(medidas("500", null, null, "100000")).pesoGramas())
                .isEqualByComparingTo("100000");
        assertThat(PecaEscritaService.validarMedidas(medidas(null, null, null, "850.0")).pesoGramas().scale())
                .isZero();
    }

    @Test
    void recusaMedidasForaDaFaixaOuComCasasDemais() {
        assertCampoInvalido(medidas("0", null, null, null), "alturaCm");
        assertCampoInvalido(medidas("500.01", null, null, null), "alturaCm");
        assertCampoInvalido(medidas(null, "-3", null, null), "larguraCm");
        assertCampoInvalido(medidas(null, "10.555", null, null), "larguraCm");
        assertCampoInvalido(medidas(null, null, "0.09", null), "profundidadeCm");
    }

    @Test
    void recusaPesoFracionarioZeradoOuAcimaDoLimite() {
        assertCampoInvalido(medidas(null, null, null, "0"), "pesoGramas");
        assertCampoInvalido(medidas(null, null, null, "12.5"), "pesoGramas");
        assertCampoInvalido(medidas(null, null, null, "100001"), "pesoGramas");
    }

    private static void assertCampoInvalido(DadosPeca.MedidasRecebidas medidas, String campo) {
        assertThatThrownBy(() -> PecaEscritaService.validarMedidas(medidas))
                .isInstanceOfSatisfying(ErroPecaException.class, erro -> {
                    assertThat(erro.status()).isEqualTo(400);
                    assertThat(erro.campo()).isEqualTo(campo);
                });
    }

    private static DadosPeca.MedidasRecebidas medidas(String altura, String largura, String profundidade, String peso) {
        return new DadosPeca.MedidasRecebidas(numero(altura), numero(largura), numero(profundidade), numero(peso));
    }

    private static BigDecimal numero(String valor) {
        return valor == null ? null : new BigDecimal(valor);
    }
}
