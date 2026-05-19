package com.unifor.os;

import com.unifor.os.disco.Disco;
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

    private static void uso() {
        System.err.println("uso:");
        System.err.println("  formatar <imagem> <totalBlocos>");
        System.err.println("  montar <imagem>");
        System.err.println("  info <imagem>");
    }
}
