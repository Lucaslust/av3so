package com.unifor.os.fs;

import com.unifor.os.disco.Disco;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class Operacoes {

    private final Sistema sis;

    public Operacoes(Sistema sis) {
        this.sis = sis;
    }

    private interface AcaoTransacional { void executar() throws IOException; }

    private void emTransacao(AcaoTransacional acao) throws IOException {
        sis.iniciarTransacao();
        try {
            acao.executar();
            sis.commitTransacao();
        } catch (com.unifor.os.disco.Disco.CrashSimulado crash) {
            sis.abortarTransacao();
            throw crash;
        } catch (IOException e) {
            sis.abortarTransacao();
            throw e;
        }
    }

    public void criarDiretorio(String caminho) throws IOException {
        emTransacao(() -> criarDiretorioInterno(caminho));
    }

    private void criarDiretorioInterno(String caminho) throws IOException {
        validarCaminhoNovo(caminho);
        int inodePai = sis.resolverPai(caminho);
        Inode pai = sis.lerInode(inodePai);
        exigirDiretorio(pai, "destino");
        String nome = Sistema.nomeFinal(caminho);
        if (Diretorio.buscar(sis.disco(), pai, nome) != null) {
            throw new IOException("já existe: " + caminho);
        }
        int numNovo = sis.alocarInode();
        int blocoDados = sis.alocarBlocoDados();

        Inode novo = new Inode();
        novo.tipo = Inode.TIPO_DIRETORIO;
        novo.criadoEm = System.currentTimeMillis();
        novo.modificadoEm = novo.criadoEm;
        novo.blocosUsados = 1;
        novo.ponteiros[0] = blocoDados;

        byte[] vazio = new byte[Disco.TAMANHO_BLOCO];
        sis.disco().escreverBloco(blocoDados, vazio);
        sis.gravarInode(novo, numNovo);

        Diretorio.adicionar(sis.disco(), novo, numNovo, new EntradaDiretorio(numNovo, "."));
        Diretorio.adicionar(sis.disco(), novo, numNovo, new EntradaDiretorio(numNovo, ".."));
        sis.gravarInode(novo, numNovo);

        Diretorio.adicionar(sis.disco(), pai, inodePai, new EntradaDiretorio(numNovo, nome));
        pai.modificadoEm = System.currentTimeMillis();
        sis.gravarInode(pai, inodePai);

        sis.persistirBitmaps();
    }

    public void apagarDiretorio(String caminho) throws IOException {
        emTransacao(() -> apagarDiretorioInterno(caminho));
    }

    private void apagarDiretorioInterno(String caminho) throws IOException {
        if (caminho.equals("/")) throw new IOException("não posso apagar raiz");
        int numero = sis.resolver(caminho);
        Inode alvo = sis.lerInode(numero);
        exigirDiretorio(alvo, caminho);
        if (!Diretorio.estaVazio(sis.disco(), alvo)) {
            throw new IOException("diretório não está vazio: " + caminho);
        }
        liberarBlocos(alvo);
        sis.liberarInode(numero);

        int inodePai = sis.resolverPai(caminho);
        Inode pai = sis.lerInode(inodePai);
        Diretorio.remover(sis.disco(), pai, Sistema.nomeFinal(caminho));
        pai.modificadoEm = System.currentTimeMillis();
        sis.gravarInode(pai, inodePai);
        sis.persistirBitmaps();
    }

    public void criarArquivo(String caminho) throws IOException {
        emTransacao(() -> criarArquivoInterno(caminho));
    }

    private void criarArquivoInterno(String caminho) throws IOException {
        validarCaminhoNovo(caminho);
        int inodePai = sis.resolverPai(caminho);
        Inode pai = sis.lerInode(inodePai);
        exigirDiretorio(pai, "destino");
        String nome = Sistema.nomeFinal(caminho);
        if (Diretorio.buscar(sis.disco(), pai, nome) != null) {
            throw new IOException("já existe: " + caminho);
        }
        int numNovo = sis.alocarInode();
        Inode novo = new Inode();
        novo.tipo = Inode.TIPO_ARQUIVO;
        novo.criadoEm = System.currentTimeMillis();
        novo.modificadoEm = novo.criadoEm;
        novo.blocosUsados = 0;
        sis.gravarInode(novo, numNovo);

        Diretorio.adicionar(sis.disco(), pai, inodePai, new EntradaDiretorio(numNovo, nome));
        pai.modificadoEm = System.currentTimeMillis();
        sis.gravarInode(pai, inodePai);
        sis.persistirBitmaps();
    }

    public void apagarArquivo(String caminho) throws IOException {
        emTransacao(() -> apagarArquivoInterno(caminho));
    }

    private void apagarArquivoInterno(String caminho) throws IOException {
        int numero = sis.resolver(caminho);
        Inode alvo = sis.lerInode(numero);
        if (!alvo.ehArquivo()) throw new IOException("não é arquivo: " + caminho);
        liberarBlocos(alvo);
        sis.liberarInode(numero);

        int inodePai = sis.resolverPai(caminho);
        Inode pai = sis.lerInode(inodePai);
        Diretorio.remover(sis.disco(), pai, Sistema.nomeFinal(caminho));
        pai.modificadoEm = System.currentTimeMillis();
        sis.gravarInode(pai, inodePai);
        sis.persistirBitmaps();
    }

    public void renomear(String origem, String destino) throws IOException {
        emTransacao(() -> renomearInterno(origem, destino));
    }

    private void renomearInterno(String origem, String destino) throws IOException {
        int inodeOrigemPai = sis.resolverPai(origem);
        int inodeDestinoPai = sis.resolverPai(destino);
        Inode paiOrigem = sis.lerInode(inodeOrigemPai);
        Inode paiDestino = sis.lerInode(inodeDestinoPai);
        exigirDiretorio(paiOrigem, "origem");
        exigirDiretorio(paiDestino, "destino");

        String nomeOrigem = Sistema.nomeFinal(origem);
        String nomeDestino = Sistema.nomeFinal(destino);

        EntradaDiretorio e = Diretorio.buscar(sis.disco(), paiOrigem, nomeOrigem);
        if (e == null) throw new IOException("não encontrado: " + origem);
        if (Diretorio.buscar(sis.disco(), paiDestino, nomeDestino) != null) {
            throw new IOException("destino já existe: " + destino);
        }
        Diretorio.remover(sis.disco(), paiOrigem, nomeOrigem);
        sis.gravarInode(paiOrigem, inodeOrigemPai);
        if (inodeOrigemPai != inodeDestinoPai) {
            paiDestino = sis.lerInode(inodeDestinoPai);
        }
        Diretorio.adicionar(sis.disco(), paiDestino, inodeDestinoPai, new EntradaDiretorio(e.inode, nomeDestino));
        sis.gravarInode(paiDestino, inodeDestinoPai);
    }

    public List<EntradaDiretorio> listar(String caminho) throws IOException {
        int numero = sis.resolver(caminho);
        Inode dir = sis.lerInode(numero);
        exigirDiretorio(dir, caminho);
        return Diretorio.ler(sis.disco(), dir);
    }

    public void escrever(String caminho, byte[] conteudo) throws IOException {
        emTransacao(() -> escreverInterno(caminho, conteudo));
    }

    private void escreverInterno(String caminho, byte[] conteudo) throws IOException {
        int numero = sis.resolver(caminho);
        Inode arq = sis.lerInode(numero);
        if (!arq.ehArquivo()) throw new IOException("não é arquivo: " + caminho);

        for (int i = 0; i < arq.blocosUsados; i++) {
            sis.liberarBlocoDados(arq.ponteiros[i]);
            arq.ponteiros[i] = Inode.PONTEIRO_VAZIO;
        }
        arq.blocosUsados = 0;
        arq.tamanho = 0;

        int totalBlocos = (conteudo.length + Disco.TAMANHO_BLOCO - 1) / Disco.TAMANHO_BLOCO;
        if (totalBlocos > Inode.PONTEIROS_DIRETOS) {
            throw new IOException("arquivo grande demais (máx " + (Inode.PONTEIROS_DIRETOS * Disco.TAMANHO_BLOCO) + " bytes)");
        }
        for (int i = 0; i < totalBlocos; i++) {
            int bloco = sis.alocarBlocoDados();
            byte[] buffer = new byte[Disco.TAMANHO_BLOCO];
            int offset = i * Disco.TAMANHO_BLOCO;
            int tamanho = Math.min(Disco.TAMANHO_BLOCO, conteudo.length - offset);
            System.arraycopy(conteudo, offset, buffer, 0, tamanho);
            sis.disco().escreverBloco(bloco, buffer);
            arq.ponteiros[i] = bloco;
        }
        arq.blocosUsados = totalBlocos;
        arq.tamanho = conteudo.length;
        arq.modificadoEm = System.currentTimeMillis();
        sis.gravarInode(arq, numero);
        sis.persistirBitmaps();
    }

    public byte[] ler(String caminho) throws IOException {
        int numero = sis.resolver(caminho);
        Inode arq = sis.lerInode(numero);
        if (!arq.ehArquivo()) throw new IOException("não é arquivo: " + caminho);
        byte[] saida = new byte[arq.tamanho];
        int restante = arq.tamanho;
        for (int i = 0; i < arq.blocosUsados && restante > 0; i++) {
            byte[] bloco = sis.disco().lerBloco(arq.ponteiros[i]);
            int tamanho = Math.min(Disco.TAMANHO_BLOCO, restante);
            System.arraycopy(bloco, 0, saida, i * Disco.TAMANHO_BLOCO, tamanho);
            restante -= tamanho;
        }
        return saida;
    }

    public void copiar(String origem, String destino) throws IOException {
        byte[] conteudo = ler(origem);
        criarArquivo(destino);
        escrever(destino, conteudo);
    }

    public void escreverTexto(String caminho, String texto) throws IOException {
        escrever(caminho, texto.getBytes(StandardCharsets.UTF_8));
    }

    public String lerTexto(String caminho) throws IOException {
        return new String(ler(caminho), StandardCharsets.UTF_8);
    }

    private void liberarBlocos(Inode inode) {
        for (int i = 0; i < inode.blocosUsados; i++) {
            if (inode.ponteiros[i] != Inode.PONTEIRO_VAZIO) {
                sis.liberarBlocoDados(inode.ponteiros[i]);
            }
        }
    }

    private void exigirDiretorio(Inode inode, String onde) throws IOException {
        if (!inode.ehDiretorio()) throw new IOException("não é diretório: " + onde);
    }

    private void validarCaminhoNovo(String caminho) throws IOException {
        if (caminho == null || !caminho.startsWith("/") || caminho.equals("/")) {
            throw new IOException("caminho inválido: " + caminho);
        }
    }
}
