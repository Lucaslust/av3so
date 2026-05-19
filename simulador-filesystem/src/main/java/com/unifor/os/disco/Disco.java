package com.unifor.os.disco;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

public class Disco implements Closeable {

    public static final int TAMANHO_BLOCO = 4096;

    private final RandomAccessFile arquivo;
    private final int totalBlocos;
    private InterceptadorEscrita interceptador;
    private boolean simularCrash = false;

    private Disco(RandomAccessFile arquivo, int totalBlocos) {
        this.arquivo = arquivo;
        this.totalBlocos = totalBlocos;
    }

    public interface InterceptadorEscrita {
        void aoEscrever(int bloco, byte[] dadoAntigo, byte[] dadoNovo) throws IOException;
    }

    public void definirInterceptador(InterceptadorEscrita i) {
        this.interceptador = i;
    }

    public void ativarSimulacaoCrash() {
        this.simularCrash = true;
    }

    public static Disco criar(File caminho, int totalBlocos) throws IOException {
        if (totalBlocos <= 0) {
            throw new IllegalArgumentException("totalBlocos deve ser > 0");
        }
        RandomAccessFile raf = new RandomAccessFile(caminho, "rw");
        raf.setLength((long) totalBlocos * TAMANHO_BLOCO);
        return new Disco(raf, totalBlocos);
    }

    public static Disco abrir(File caminho) throws IOException {
        RandomAccessFile raf = new RandomAccessFile(caminho, "rw");
        long tamanho = raf.length();
        if (tamanho % TAMANHO_BLOCO != 0) {
            raf.close();
            throw new IOException("imagem com tamanho inválido: " + tamanho);
        }
        return new Disco(raf, (int) (tamanho / TAMANHO_BLOCO));
    }

    public int totalBlocos() {
        return totalBlocos;
    }

    public byte[] lerBloco(int numero) throws IOException {
        validarBloco(numero);
        byte[] buffer = new byte[TAMANHO_BLOCO];
        arquivo.seek((long) numero * TAMANHO_BLOCO);
        arquivo.readFully(buffer);
        return buffer;
    }

    public void escreverBloco(int numero, byte[] dados) throws IOException {
        if (interceptador != null) {
            byte[] antigo = lerBloco(numero);
            interceptador.aoEscrever(numero, antigo, dados);
            if (simularCrash) {
                throw new CrashSimulado();
            }
        }
        escreverBlocoDireto(numero, dados);
    }

    public void escreverBlocoDireto(int numero, byte[] dados) throws IOException {
        validarBloco(numero);
        if (dados.length != TAMANHO_BLOCO) {
            throw new IllegalArgumentException("bloco deve ter " + TAMANHO_BLOCO + " bytes");
        }
        arquivo.seek((long) numero * TAMANHO_BLOCO);
        arquivo.write(dados);
    }

    public static class CrashSimulado extends IOException {
        public CrashSimulado() { super("crash simulado"); }
    }

    public void sincronizar() throws IOException {
        arquivo.getFD().sync();
    }

    @Override
    public void close() throws IOException {
        arquivo.close();
    }

    private void validarBloco(int numero) {
        if (numero < 0 || numero >= totalBlocos) {
            throw new IndexOutOfBoundsException("bloco fora do disco: " + numero);
        }
    }
}
