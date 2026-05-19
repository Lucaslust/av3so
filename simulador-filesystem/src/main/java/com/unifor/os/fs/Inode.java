package com.unifor.os.fs;

import com.unifor.os.disco.Disco;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class Inode {

    public static final int TIPO_LIVRE = 0;
    public static final int TIPO_ARQUIVO = 1;
    public static final int TIPO_DIRETORIO = 2;

    public static final int PONTEIROS_DIRETOS = 24;
    public static final int PONTEIRO_VAZIO = -1;

    public int tipo;
    public int tamanho;
    public long criadoEm;
    public long modificadoEm;
    public int blocosUsados;
    public final int[] ponteiros = new int[PONTEIROS_DIRETOS];

    public Inode() {
        this.tipo = TIPO_LIVRE;
        for (int i = 0; i < PONTEIROS_DIRETOS; i++) {
            ponteiros[i] = PONTEIRO_VAZIO;
        }
    }

    public static Inode ler(Disco disco, Superblock sb, int numero) throws IOException {
        validarNumero(sb, numero);
        int blocoRelativo = numero / Formatador.INODES_POR_BLOCO;
        int offset = (numero % Formatador.INODES_POR_BLOCO) * Superblock.TAMANHO_INODE;
        byte[] bloco = disco.lerBloco(sb.blocoInicioInodes + blocoRelativo);
        ByteBuffer bb = ByteBuffer.wrap(bloco, offset, Superblock.TAMANHO_INODE).order(ByteOrder.BIG_ENDIAN);
        Inode inode = new Inode();
        inode.tipo = bb.getInt();
        inode.tamanho = bb.getInt();
        inode.criadoEm = bb.getLong();
        inode.modificadoEm = bb.getLong();
        inode.blocosUsados = bb.getInt();
        bb.getInt();
        for (int i = 0; i < PONTEIROS_DIRETOS; i++) {
            inode.ponteiros[i] = bb.getInt();
        }
        return inode;
    }

    public void gravar(Disco disco, Superblock sb, int numero) throws IOException {
        validarNumero(sb, numero);
        int blocoRelativo = numero / Formatador.INODES_POR_BLOCO;
        int offset = (numero % Formatador.INODES_POR_BLOCO) * Superblock.TAMANHO_INODE;
        int blocoAbsoluto = sb.blocoInicioInodes + blocoRelativo;
        byte[] bloco = disco.lerBloco(blocoAbsoluto);
        ByteBuffer bb = ByteBuffer.wrap(bloco, offset, Superblock.TAMANHO_INODE).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(tipo);
        bb.putInt(tamanho);
        bb.putLong(criadoEm);
        bb.putLong(modificadoEm);
        bb.putInt(blocosUsados);
        bb.putInt(0);
        for (int i = 0; i < PONTEIROS_DIRETOS; i++) {
            bb.putInt(ponteiros[i]);
        }
        disco.escreverBloco(blocoAbsoluto, bloco);
    }

    public boolean ehDiretorio() {
        return tipo == TIPO_DIRETORIO;
    }

    public boolean ehArquivo() {
        return tipo == TIPO_ARQUIVO;
    }

    private static void validarNumero(Superblock sb, int numero) {
        if (numero < 0 || numero >= sb.totalInodes) {
            throw new IndexOutOfBoundsException("inode fora da tabela: " + numero);
        }
    }
}
