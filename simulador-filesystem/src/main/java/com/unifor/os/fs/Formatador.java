package com.unifor.os.fs;

import com.unifor.os.disco.Disco;

import java.io.File;
import java.io.IOException;

public class Formatador {

    public static final int INODES_POR_BLOCO = Disco.TAMANHO_BLOCO / Superblock.TAMANHO_INODE;
    public static final int FRACAO_INODES = 32;
    public static final int MAX_INODES = Disco.TAMANHO_BLOCO * 8;
    public static final int MAX_BLOCOS = Disco.TAMANHO_BLOCO * 8;
    public static final int FRACAO_JOURNAL = 4;
    public static final int MINIMO_BLOCOS_JOURNAL = 64;

    public static Superblock formatar(File caminho, int totalBlocos) throws IOException {
        if (totalBlocos < 32) {
            throw new IllegalArgumentException("imagem muito pequena: mínimo 32 blocos");
        }
        if (totalBlocos > MAX_BLOCOS) {
            throw new IllegalArgumentException("imagem grande demais: máximo " + MAX_BLOCOS + " blocos");
        }

        int blocoBitmapBlocos = 1;
        int blocoBitmapInodes = 2;

        int blocosParaInodes = Math.max(1, totalBlocos / FRACAO_INODES);
        int totalInodes = Math.min(blocosParaInodes * INODES_POR_BLOCO, MAX_INODES);
        blocosParaInodes = totalInodes / INODES_POR_BLOCO;
        int blocoInicioInodes = 3;

        int blocosJournal = Math.max(MINIMO_BLOCOS_JOURNAL, totalBlocos / FRACAO_JOURNAL);
        int blocoInicioJournal = totalBlocos - blocosJournal;

        int blocoInicioDados = blocoInicioInodes + blocosParaInodes;

        if (blocoInicioDados >= blocoInicioJournal) {
            throw new IllegalArgumentException("imagem pequena demais para o layout pedido");
        }

        try (Disco disco = Disco.criar(caminho, totalBlocos)) {
            zerarFaixa(disco, 0, totalBlocos);

            Superblock sb = new Superblock(
                    totalBlocos,
                    totalInodes,
                    blocoBitmapBlocos,
                    blocoBitmapInodes,
                    blocoInicioInodes,
                    blocoInicioDados,
                    blocoInicioJournal,
                    blocosJournal,
                    Superblock.INODE_INVALIDO
            );
            sb.gravar(disco);
            disco.sincronizar();
            return sb;
        }
    }

    private static void zerarFaixa(Disco disco, int inicio, int quantidade) throws IOException {
        byte[] vazio = new byte[Disco.TAMANHO_BLOCO];
        for (int i = 0; i < quantidade; i++) {
            disco.escreverBloco(inicio + i, vazio);
        }
    }
}
