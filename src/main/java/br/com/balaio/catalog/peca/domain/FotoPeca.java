package br.com.balaio.catalog.peca.domain;

import java.io.Serializable;

public record FotoPeca(String id, String nome, String url, int ordem) implements Serializable {
}
