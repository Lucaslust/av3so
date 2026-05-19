package com.unifor.os.journal;

import com.unifor.os.disco.Disco;
import com.unifor.os.fs.Superblock;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Journal {

    public static final int MAGIC_CABECALHO = 0x4A524E4C;

    private final Disco disco;
    private final int blocoInicio;
    private final int totalBlocos;
    private int proximaPosicao;
    private int proximoTxId;

    public Journal(Disco disco, Superblock sb) throws IOException {
        this.disco = disco;
        this.blocoInicio = sb.blocoInicioJournal;
        this.totalBlocos = sb.totalBlocosJournal;
        lerCabecalho();
    }

    private void lerCabecalho() throws IOException {
        byte[] cab = disco.lerBloco(blocoInicio);
        ByteBuffer bb = ByteBuffer.wrap(cab).order(ByteOrder.BIG_ENDIAN);
        int magic = bb.getInt();
        if (magic != MAGIC_CABECALHO) {
            proximaPosicao = 1;
            proximoTxId = 1;
            gravarCabecalho();
        } else {
            proximaPosicao = bb.getInt();
            proximoTxId = bb.getInt();
            if (proximaPosicao < 1 || proximaPosicao >= totalBlocos) proximaPosicao = 1;
            if (proximoTxId < 1) proximoTxId = 1;
        }
    }

    public void gravarCabecalho() throws IOException {
        byte[] cab = new byte[Disco.TAMANHO_BLOCO];
        ByteBuffer bb = ByteBuffer.wrap(cab).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(MAGIC_CABECALHO);
        bb.putInt(proximaPosicao);
        bb.putInt(proximoTxId);
        disco.escreverBlocoDireto(blocoInicio, cab);
    }

    public int novoTxId() {
        return proximoTxId++;
    }

    public void registrarBegin(int txId) throws IOException {
        byte[] bloco = new byte[Disco.TAMANHO_BLOCO];
        ByteBuffer bb = ByteBuffer.wrap(bloco).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(TipoRegistro.BEGIN);
        bb.putInt(txId);
        escreverEAvancar(1, new byte[][]{ bloco });
        disco.sincronizar();
    }

    public void registrarEscrita(int txId, int blocoAlvo, byte[] dadoAntigo, byte[] dadoNovo) throws IOException {
        byte[] cab = new byte[Disco.TAMANHO_BLOCO];
        ByteBuffer bb = ByteBuffer.wrap(cab).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(TipoRegistro.WRITE_BLOCK);
        bb.putInt(txId);
        bb.putInt(blocoAlvo);
        escreverEAvancar(3, new byte[][]{ cab, dadoAntigo, dadoNovo });
        disco.sincronizar();
    }

    public void registrarCommit(int txId) throws IOException {
        byte[] bloco = new byte[Disco.TAMANHO_BLOCO];
        ByteBuffer bb = ByteBuffer.wrap(bloco).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(TipoRegistro.COMMIT);
        bb.putInt(txId);
        escreverEAvancar(1, new byte[][]{ bloco });
        disco.sincronizar();
        gravarCabecalho();
        disco.sincronizar();
    }

    private void escreverEAvancar(int qtd, byte[][] blocos) throws IOException {
        if (proximaPosicao + qtd >= totalBlocos) {
            throw new IOException("journal cheio - reinicie o sistema");
        }
        for (int i = 0; i < qtd; i++) {
            disco.escreverBlocoDireto(blocoInicio + proximaPosicao + i, blocos[i]);
        }
        proximaPosicao += qtd;
    }

    public void aplicarRecuperacao() throws IOException {
        List<Registro> registros = lerTodos();
        Map<Integer, Boolean> comCommit = new HashMap<>();
        for (Registro r : registros) {
            if (r.tipo == TipoRegistro.COMMIT) comCommit.put(r.txId, true);
        }
        int redoFeitos = 0, undoFeitos = 0;
        for (Registro r : registros) {
            if (r.tipo != TipoRegistro.WRITE_BLOCK) continue;
            if (comCommit.getOrDefault(r.txId, false)) {
                disco.escreverBlocoDireto(r.blocoAlvo, r.dadoNovo);
                redoFeitos++;
            } else {
                disco.escreverBlocoDireto(r.blocoAlvo, r.dadoAntigo);
                undoFeitos++;
            }
        }
        if (!registros.isEmpty()) {
            disco.sincronizar();
            System.out.println("[journal] recuperação: redo=" + redoFeitos + " undo=" + undoFeitos);
        }
        limpar();
    }

    public void limpar() throws IOException {
        byte[] vazio = new byte[Disco.TAMANHO_BLOCO];
        for (int i = 1; i < totalBlocos; i++) {
            disco.escreverBlocoDireto(blocoInicio + i, vazio);
        }
        proximaPosicao = 1;
        gravarCabecalho();
        disco.sincronizar();
    }

    private static class Registro {
        int tipo;
        int txId;
        int blocoAlvo;
        byte[] dadoAntigo;
        byte[] dadoNovo;
    }

    private List<Registro> lerTodos() throws IOException {
        List<Registro> registros = new ArrayList<>();
        int p = 1;
        while (p < totalBlocos) {
            byte[] bloco = disco.lerBloco(blocoInicio + p);
            ByteBuffer bb = ByteBuffer.wrap(bloco).order(ByteOrder.BIG_ENDIAN);
            int tipo = bb.getInt();
            if (tipo == TipoRegistro.VAZIO) break;
            Registro r = new Registro();
            r.tipo = tipo;
            r.txId = bb.getInt();
            if (tipo == TipoRegistro.WRITE_BLOCK) {
                r.blocoAlvo = bb.getInt();
                if (p + 2 >= totalBlocos) break;
                r.dadoAntigo = disco.lerBloco(blocoInicio + p + 1);
                r.dadoNovo = disco.lerBloco(blocoInicio + p + 2);
                p += 3;
            } else {
                p += 1;
            }
            registros.add(r);
        }
        return registros;
    }
}
