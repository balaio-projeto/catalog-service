package br.com.balaio.catalog.peca.application;

public class FotoStorageIndisponivelException extends RuntimeException {
    public FotoStorageIndisponivelException() {
        super("Não foi possível enviar ou carregar as fotos agora. Tente novamente em alguns instantes.");
    }
}
