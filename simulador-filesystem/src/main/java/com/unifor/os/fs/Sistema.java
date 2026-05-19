package com.unifor.os.fs;

import com.unifor.os.disco.Disco;
import com.unifor.os.journal.Journal;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;

public class Sistema implements Closeable {

    private final Disco disco;
    private Superblock sb;
    private final Bitmap bitmapBlocos;
    private final Bitmap bitmapInodes;
    private final Journal journal;
    private int inodeRaiz;
    private int txAtual = -1;

    private Sistema(Disco disco, Superblock sb, Bitmap bbB, Bitmap bbI, Journal journal) {
        this.disco = disco;
        this.sb = sb;
        this.bitmapBlocos = bbB;
        this.bitmapInodes = bbI;
        this.journal = journal;
        this.inodeRaiz = sb.inodeRaiz;
    }

    public static Sistema montar(File caminho) throws IOException {
        Disco disco = Disco.abrir(caminho);
        Superblock sb = Superblock.ler(disco);
        Journal journal = new Journal(disco, sb);
        journal.aplicarRecuperacao();
        sb = Superblock.ler(disco);
        Bitmap bbB = new Bitmap(disco, sb.blocoBitmapBlocos, sb.totalBlocos);
        Bitmap bbI = new Bitmap(disco, sb.blocoBitmapInodes, sb.totalInodes);
        Sistema sis = new Sistema(disco, sb, bbB, bbI, journal);
        if (sb.inodeRaiz == Superblock.INODE_INVALIDO) {
            sis.criarRaiz();
        }
        return sis;
    }

    public Journal journal() { return journal; }

    public void iniciarTransacao() throws IOException {
        if (txAtual != -1) throw new IOException("já existe transação aberta");
        txAtual = journal.novoTxId();
        journal.registrarBegin(txAtual);
        disco.definirInterceptador((bloco, antigo, novo) ->
                journal.registrarEscrita(txAtual, bloco, antigo, novo));
    }

    public void commitTransacao() throws IOException {
        if (txAtual == -1) return;
        disco.definirInterceptador(null);
        journal.registrarCommit(txAtual);
        journal.limpar();
        txAtual = -1;
    }

    public void abortarTransacao() {
        disco.definirInterceptador(null);
        txAtual = -1;
        try { journal.limpar(); } catch (IOException ignored) {}
    }

    public Disco disco() { return disco; }
    public Superblock superblock() { return sb; }
    public int inodeRaiz() { return inodeRaiz; }

    private void criarRaiz() throws IOException {
        marcarBlocosReservados();
        int numInode = bitmapInodes.alocar();
        if (numInode < 0) throw new IOException("sem inodes livres");
        int blocoDados = alocarBlocoDados();

        Inode raiz = new Inode();
        raiz.tipo = Inode.TIPO_DIRETORIO;
        raiz.tamanho = 0;
        raiz.criadoEm = System.currentTimeMillis();
        raiz.modificadoEm = raiz.criadoEm;
        raiz.blocosUsados = 1;
        raiz.ponteiros[0] = blocoDados;

        byte[] vazio = new byte[Disco.TAMANHO_BLOCO];
        disco.escreverBloco(blocoDados, vazio);
        raiz.gravar(disco, sb, numInode);

        Diretorio.adicionar(disco, raiz, numInode, new EntradaDiretorio(numInode, "."));
        Diretorio.adicionar(disco, raiz, numInode, new EntradaDiretorio(numInode, ".."));
        raiz.gravar(disco, sb, numInode);

        this.inodeRaiz = numInode;
        this.sb = new Superblock(sb.totalBlocos, sb.totalInodes, sb.blocoBitmapBlocos, sb.blocoBitmapInodes,
                sb.blocoInicioInodes, sb.blocoInicioDados, sb.blocoInicioJournal, sb.totalBlocosJournal, numInode);
        sb.gravar(disco);
        bitmapBlocos.gravar();
        bitmapInodes.gravar();
        disco.sincronizar();
    }

    private void marcarBlocosReservados() throws IOException {
        for (int b = 0; b < sb.blocoInicioDados; b++) bitmapBlocos.marcar(b);
        for (int b = sb.blocoInicioJournal; b < sb.totalBlocos; b++) bitmapBlocos.marcar(b);
        bitmapBlocos.gravar();
    }

    public int alocarBlocoDados() throws IOException {
        for (int b = sb.blocoInicioDados; b < sb.blocoInicioJournal; b++) {
            if (!bitmapBlocos.estaOcupado(b)) {
                bitmapBlocos.marcar(b);
                return b;
            }
        }
        throw new IOException("sem blocos de dados livres");
    }

    public void liberarBlocoDados(int bloco) {
        bitmapBlocos.liberar(bloco);
    }

    public int alocarInode() throws IOException {
        int n = bitmapInodes.alocar();
        if (n < 0) throw new IOException("sem inodes livres");
        return n;
    }

    public void liberarInode(int n) {
        bitmapInodes.liberar(n);
    }

    public void persistirBitmaps() throws IOException {
        bitmapBlocos.gravar();
        bitmapInodes.gravar();
    }

    public Inode lerInode(int numero) throws IOException {
        return Inode.ler(disco, sb, numero);
    }

    public void gravarInode(Inode inode, int numero) throws IOException {
        inode.gravar(disco, sb, numero);
    }

    public int resolver(String caminho) throws IOException {
        if (caminho == null || caminho.isEmpty() || caminho.equals("/")) return inodeRaiz;
        if (!caminho.startsWith("/")) throw new IOException("caminho deve ser absoluto: " + caminho);
        String[] partes = caminho.substring(1).split("/");
        int atual = inodeRaiz;
        for (String parte : partes) {
            if (parte.isEmpty()) continue;
            Inode dir = lerInode(atual);
            if (!dir.ehDiretorio()) throw new IOException("não é diretório: " + caminho);
            EntradaDiretorio e = Diretorio.buscar(disco, dir, parte);
            if (e == null) throw new IOException("não encontrado: " + caminho);
            atual = e.inode;
        }
        return atual;
    }

    public int resolverPai(String caminho) throws IOException {
        String pai = caminhoPai(caminho);
        return resolver(pai);
    }

    public static String caminhoPai(String caminho) {
        if (caminho.equals("/")) throw new IllegalArgumentException("raiz não tem pai");
        int idx = caminho.lastIndexOf('/');
        if (idx == 0) return "/";
        return caminho.substring(0, idx);
    }

    public static String nomeFinal(String caminho) {
        int idx = caminho.lastIndexOf('/');
        return caminho.substring(idx + 1);
    }

    @Override
    public void close() throws IOException {
        disco.sincronizar();
        disco.close();
    }
}
