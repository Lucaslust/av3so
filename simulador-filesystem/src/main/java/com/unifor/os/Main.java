package com.unifor.os;

import com.unifor.os.disco.Disco;
import com.unifor.os.fs.FileSystemSimulator;
import com.unifor.os.fs.Formatador;
import com.unifor.os.fs.Superblock;
import com.unifor.os.shell.Shell;

import java.io.File;
import java.io.IOException;

public class Main {

    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            uso();
            System.exit(1);
        }

        switch (args[0]) {
            case "formatar" -> comandoFormatar(args);
            case "info" -> comandoInfo(args);
            case "montar" -> comandoMontar(args);
            case "demo" -> comandoDemo(args);
            default -> {
                uso();
                System.exit(1);
            }
        }
    }

    private static void comandoFormatar(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("uso: formatar <imagem> <totalBlocos>");
            System.exit(1);
        }
        File caminho = new File(args[1]);
        int totalBlocos = Integer.parseInt(args[2]);
        Superblock sb = Formatador.formatar(caminho, totalBlocos);
        System.out.println("imagem formatada: " + caminho.getAbsolutePath());
        System.out.println(sb);
    }

    private static void comandoInfo(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("uso: info <imagem>");
            System.exit(1);
        }
        try (Disco disco = Disco.abrir(new File(args[1]))) {
            Superblock sb = Superblock.ler(disco);
            System.out.println("blocos no disco: " + disco.totalBlocos());
            System.out.println(sb);
        }
    }

    private static void comandoMontar(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("uso: montar <imagem>");
            System.exit(1);
        }
        Shell.executar(new File(args[1]));
    }

    /**
     * Demonstracao no estilo "chamadas de metodos": cada linha abaixo e' uma
     * chamada da fachada FileSystemSimulator, exatamente como sugere o enunciado.
     */
    private static void comandoDemo(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("uso: demo <imagem>");
            System.exit(1);
        }
        try (FileSystemSimulator fs = FileSystemSimulator.montar(new File(args[1]))) {
            System.out.println("[demo] criando diretorio /docs");
            fs.criarDiretorio("/docs");

            System.out.println("[demo] criando e escrevendo /docs/a.txt");
            fs.criarArquivo("/docs/a.txt");
            fs.escreverArquivo("/docs/a.txt", "ola mundo do simulador");

            System.out.println("[demo] lendo /docs/a.txt -> " + fs.lerArquivo("/docs/a.txt"));

            System.out.println("[demo] copiando para /docs/b.txt");
            fs.copiarArquivo("/docs/a.txt", "/docs/b.txt");

            System.out.println("[demo] renomeando /docs/b.txt -> /docs/c.txt");
            fs.renomearArquivo("/docs/b.txt", "/docs/c.txt");

            System.out.println("[demo] apagando /docs/a.txt");
            fs.apagarArquivo("/docs/a.txt");

            System.out.println("[demo] conteudo final de /docs:");
            fs.listarDiretorio("/docs").forEach(e ->
                    System.out.println("    " + e.nome + "  (inode " + e.inode + ")"));
        }
        System.out.println("[demo] concluido.");
    }

    private static void uso() {
        System.err.println("uso:");
        System.err.println("  formatar <imagem> <totalBlocos>");
        System.err.println("  montar <imagem>");
        System.err.println("  demo <imagem>");
        System.err.println("  info <imagem>");
    }
}
