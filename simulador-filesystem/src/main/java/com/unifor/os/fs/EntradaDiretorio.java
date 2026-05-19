package com.unifor.os.fs;

import java.nio.charset.StandardCharsets;

public class EntradaDiretorio {

    public static final int TAMANHO = 64;
    public static final int TAMANHO_NOME_MAX = 56;
    public static final int INODE_VAZIO = -1;

    public final int inode;
    public final String nome;

    public EntradaDiretorio(int inode, String nome) {
        if (nome.getBytes(StandardCharsets.UTF_8).length > TAMANHO_NOME_MAX) {
            throw new IllegalArgumentException("nome longo demais: " + nome);
        }
        this.inode = inode;
        this.nome = nome;
    }

    public boolean ehVazia() {
        return inode == INODE_VAZIO;
    }

    public static EntradaDiretorio vazia() {
        return new EntradaDiretorio(INODE_VAZIO, "");
    }
}
