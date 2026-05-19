package com.unifor.os.fs;

import com.unifor.os.disco.Disco;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class Diretorio {

    public static final int ENTRADAS_POR_BLOCO = Disco.TAMANHO_BLOCO / EntradaDiretorio.TAMANHO;

    public static List<EntradaDiretorio> ler(Disco disco, Inode inode) throws IOException {
        if (!inode.ehDiretorio()) {
            throw new IllegalStateException("inode não é diretório");
        }
        List<EntradaDiretorio> entradas = new ArrayList<>();
        for (int p = 0; p < inode.blocosUsados; p++) {
            int blocoDados = inode.ponteiros[p];
            if (blocoDados == Inode.PONTEIRO_VAZIO) continue;
            byte[] bloco = disco.lerBloco(blocoDados);
            for (int i = 0; i < ENTRADAS_POR_BLOCO; i++) {
                EntradaDiretorio entrada = decodificar(bloco, i * EntradaDiretorio.TAMANHO);
                if (!entrada.ehVazia()) entradas.add(entrada);
            }
        }
        return entradas;
    }

    public static EntradaDiretorio buscar(Disco disco, Inode inode, String nome) throws IOException {
        for (EntradaDiretorio e : ler(disco, inode)) {
            if (e.nome.equals(nome)) return e;
        }
        return null;
    }

    public static void adicionar(Disco disco, Inode inode, int numeroInode, EntradaDiretorio nova) throws IOException {
        for (int p = 0; p < inode.blocosUsados; p++) {
            int blocoDados = inode.ponteiros[p];
            byte[] bloco = disco.lerBloco(blocoDados);
            for (int i = 0; i < ENTRADAS_POR_BLOCO; i++) {
                int offset = i * EntradaDiretorio.TAMANHO;
                EntradaDiretorio existente = decodificar(bloco, offset);
                if (existente.ehVazia()) {
                    codificar(bloco, offset, nova);
                    disco.escreverBloco(blocoDados, bloco);
                    inode.tamanho += EntradaDiretorio.TAMANHO;
                    return;
                }
            }
        }
        throw new IOException("diretório cheio");
    }

    public static void remover(Disco disco, Inode inode, String nome) throws IOException {
        for (int p = 0; p < inode.blocosUsados; p++) {
            int blocoDados = inode.ponteiros[p];
            byte[] bloco = disco.lerBloco(blocoDados);
            boolean alterado = false;
            for (int i = 0; i < ENTRADAS_POR_BLOCO; i++) {
                int offset = i * EntradaDiretorio.TAMANHO;
                EntradaDiretorio existente = decodificar(bloco, offset);
                if (!existente.ehVazia() && existente.nome.equals(nome)) {
                    codificar(bloco, offset, EntradaDiretorio.vazia());
                    alterado = true;
                    inode.tamanho -= EntradaDiretorio.TAMANHO;
                    break;
                }
            }
            if (alterado) {
                disco.escreverBloco(blocoDados, bloco);
                return;
            }
        }
        throw new IOException("entrada não encontrada: " + nome);
    }

    public static boolean estaVazio(Disco disco, Inode inode) throws IOException {
        return ler(disco, inode).stream()
                .allMatch(e -> e.nome.equals(".") || e.nome.equals(".."));
    }

    private static EntradaDiretorio decodificar(byte[] bloco, int offset) {
        ByteBuffer bb = ByteBuffer.wrap(bloco, offset, EntradaDiretorio.TAMANHO).order(ByteOrder.BIG_ENDIAN);
        int inode = bb.getInt();
        int tamanhoNome = bb.getInt();
        if (inode == EntradaDiretorio.INODE_VAZIO || tamanhoNome <= 0) {
            return EntradaDiretorio.vazia();
        }
        byte[] nomeBytes = new byte[tamanhoNome];
        bb.get(nomeBytes);
        return new EntradaDiretorio(inode, new String(nomeBytes, StandardCharsets.UTF_8));
    }

    private static void codificar(byte[] bloco, int offset, EntradaDiretorio entrada) {
        ByteBuffer bb = ByteBuffer.wrap(bloco, offset, EntradaDiretorio.TAMANHO).order(ByteOrder.BIG_ENDIAN);
        if (entrada.ehVazia()) {
            for (int i = 0; i < EntradaDiretorio.TAMANHO; i++) bloco[offset + i] = 0;
            ByteBuffer bb2 = ByteBuffer.wrap(bloco, offset, EntradaDiretorio.TAMANHO).order(ByteOrder.BIG_ENDIAN);
            bb2.putInt(EntradaDiretorio.INODE_VAZIO);
            return;
        }
        byte[] nomeBytes = entrada.nome.getBytes(StandardCharsets.UTF_8);
        bb.putInt(entrada.inode);
        bb.putInt(nomeBytes.length);
        bb.put(nomeBytes);
        for (int i = nomeBytes.length; i < EntradaDiretorio.TAMANHO_NOME_MAX; i++) {
            bb.put((byte) 0);
        }
    }
}
