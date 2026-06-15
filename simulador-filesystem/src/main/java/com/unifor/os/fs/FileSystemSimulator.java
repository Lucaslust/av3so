package com.unifor.os.fs;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Fachada de alto nivel do simulador de sistema de arquivos.
 *
 * Reune, num unico objeto e com nomes proximos do enunciado, todas as operacoes
 * pedidas no trabalho:
 *
 *   - copiar / apagar / renomear arquivos;
 *   - criar / apagar / renomear diretorios;
 *   - listar o conteudo de um diretorio.
 *
 * Cada metodo aqui apenas delega para o nucleo do simulador. Quem faz o trabalho
 * pesado e' a classe {@link Operacoes} (que envelopa cada operacao numa transacao
 * de journaling Write-Ahead Logging) sobre o {@link Sistema} (que controla disco,
 * inodes, bitmaps e o journal). Esta classe existe para oferecer uma API limpa de
 * "chamadas de metodos", como sugerido no enunciado.
 *
 * Uso tipico:
 *
 * <pre>
 *   try (FileSystemSimulator fs = FileSystemSimulator.montar(new File("disco.img"))) {
 *       fs.criarDiretorio("/docs");
 *       fs.criarArquivo("/docs/a.txt");
 *       fs.escreverArquivo("/docs/a.txt", "ola mundo");
 *       fs.copiarArquivo("/docs/a.txt", "/docs/b.txt");
 *       fs.renomearArquivo("/docs/b.txt", "/docs/c.txt");
 *       fs.apagarArquivo("/docs/a.txt");
 *       System.out.println(fs.listarDiretorio("/docs"));
 *   }
 * </pre>
 */
public class FileSystemSimulator implements Closeable {

    private final Sistema sistema;
    private final Operacoes operacoes;

    private FileSystemSimulator(Sistema sistema) {
        this.sistema = sistema;
        this.operacoes = new Operacoes(sistema);
    }

    /**
     * Monta uma imagem ja formatada (ver {@link Formatador}) e devolve o simulador
     * pronto para uso. A montagem ja aplica a recuperacao do journal, se houver
     * alguma transacao pendente de um crash anterior.
     */
    public static FileSystemSimulator montar(File imagem) throws IOException {
        return new FileSystemSimulator(Sistema.montar(imagem));
    }

    // ----------------------------------------------------------------- Arquivos

    /** Cria um arquivo vazio no caminho indicado. */
    public void criarArquivo(String caminho) throws IOException {
        operacoes.criarArquivo(caminho);
    }

    /** Copia o arquivo de origem para um novo arquivo no destino. */
    public void copiarArquivo(String origem, String destino) throws IOException {
        operacoes.copiar(origem, destino);
    }

    /** Apaga o arquivo indicado, liberando seus blocos e inode. */
    public void apagarArquivo(String caminho) throws IOException {
        operacoes.apagarArquivo(caminho);
    }

    /** Renomeia (ou move) o arquivo de origem para o destino. */
    public void renomearArquivo(String origem, String destino) throws IOException {
        operacoes.renomear(origem, destino);
    }

    /** Escreve (substituindo todo o conteudo) texto UTF-8 no arquivo. */
    public void escreverArquivo(String caminho, String conteudo) throws IOException {
        operacoes.escreverTexto(caminho, conteudo);
    }

    /** Le o conteudo do arquivo como texto UTF-8. */
    public String lerArquivo(String caminho) throws IOException {
        return operacoes.lerTexto(caminho);
    }

    // --------------------------------------------------------------- Diretorios

    /** Cria um diretorio (com as entradas "." e "..") no caminho indicado. */
    public void criarDiretorio(String caminho) throws IOException {
        operacoes.criarDiretorio(caminho);
    }

    /** Apaga um diretorio, desde que esteja vazio. */
    public void apagarDiretorio(String caminho) throws IOException {
        operacoes.apagarDiretorio(caminho);
    }

    /** Renomeia (ou move) um diretorio de origem para o destino. */
    public void renomearDiretorio(String origem, String destino) throws IOException {
        operacoes.renomear(origem, destino);
    }

    /** Lista as entradas (arquivos e subdiretorios) de um diretorio. */
    public List<EntradaDiretorio> listarDiretorio(String caminho) throws IOException {
        return operacoes.listar(caminho);
    }

    // ------------------------------------------------------------------ Acesso

    /** Acesso ao nucleo, para usos avancados (ex.: imprimir o superblock). */
    public Sistema sistema() {
        return sistema;
    }

    /** Acesso direto a camada de operacoes transacionais. */
    public Operacoes operacoes() {
        return operacoes;
    }

    @Override
    public void close() throws IOException {
        sistema.close();
    }
}
