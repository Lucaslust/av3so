package com.unifor.os.shell;

import com.unifor.os.disco.Disco;
import com.unifor.os.fs.EntradaDiretorio;
import com.unifor.os.fs.Operacoes;
import com.unifor.os.fs.Sistema;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;

public class Shell {

    private final Sistema sis;
    private final Operacoes op;
    private String diretorioAtual = "/";
    private boolean rodando = true;

    public Shell(Sistema sis) {
        this.sis = sis;
        this.op = new Operacoes(sis);
    }

    public static void executar(File imagem) throws IOException {
        try (Sistema sis = Sistema.montar(imagem)) {
            new Shell(sis).laco();
        }
    }

    public void laco() throws IOException {
        BufferedReader leitor = new BufferedReader(new InputStreamReader(System.in));
        System.out.println("Simulador de Sistema de Arquivos. digite 'ajuda' para comandos.");
        while (rodando) {
            System.out.print(diretorioAtual + " > ");
            System.out.flush();
            String linha = leitor.readLine();
            if (linha == null) break;
            linha = linha.trim();
            if (linha.isEmpty()) continue;
            try {
                executarLinha(linha);
            } catch (Disco.CrashSimulado crash) {
                System.out.println("[crash] simulação ativada — encerrando sem commit");
                System.exit(2);
            } catch (IOException e) {
                System.out.println("erro: " + e.getMessage());
            }
        }
    }

    private void executarLinha(String linha) throws IOException {
        String[] partes = linha.split("\\s+", 4);
        String cmd = partes[0];
        switch (cmd) {
            case "ajuda", "help" -> ajuda();
            case "sair", "exit" -> rodando = false;
            case "ls" -> listar(arg(partes, 1, diretorioAtual));
            case "cd" -> mudarDir(arg(partes, 1, "/"));
            case "pwd" -> System.out.println(diretorioAtual);
            case "mkdir" -> op.criarDiretorio(resolver(exigir(partes, 1)));
            case "rmdir" -> op.apagarDiretorio(resolver(exigir(partes, 1)));
            case "touch" -> op.criarArquivo(resolver(exigir(partes, 1)));
            case "rm" -> op.apagarArquivo(resolver(exigir(partes, 1)));
            case "mv" -> op.renomear(resolver(exigir(partes, 1)), resolver(exigir(partes, 2)));
            case "cp" -> op.copiar(resolver(exigir(partes, 1)), resolver(exigir(partes, 2)));
            case "cat" -> System.out.println(op.lerTexto(resolver(exigir(partes, 1))));
            case "write" -> escreverArquivo(partes);
            case "info" -> System.out.println(sis.superblock());
            case "crash" -> {
                System.out.println("ativando crash na próxima escrita...");
                sis.disco().ativarSimulacaoCrash();
            }
            default -> System.out.println("comando desconhecido: " + cmd);
        }
    }

    private void escreverArquivo(String[] partes) throws IOException {
        if (partes.length < 3) {
            System.out.println("uso: write <caminho> <texto...>");
            return;
        }
        String caminho = resolver(partes[1]);
        String texto = linhaJuntar(partes, 2);
        op.escreverTexto(caminho, texto);
    }

    private String linhaJuntar(String[] partes, int desde) {
        StringBuilder sb = new StringBuilder();
        for (int i = desde; i < partes.length; i++) {
            if (i > desde) sb.append(' ');
            sb.append(partes[i]);
        }
        return sb.toString();
    }

    private void listar(String caminho) throws IOException {
        List<EntradaDiretorio> entradas = op.listar(caminho);
        for (EntradaDiretorio e : entradas) {
            System.out.println("  " + e.nome + "  (inode " + e.inode + ")");
        }
    }

    private void mudarDir(String caminho) throws IOException {
        String alvo = resolver(caminho);
        int numero = sis.resolver(alvo);
        if (!sis.lerInode(numero).ehDiretorio()) {
            throw new IOException("não é diretório: " + alvo);
        }
        diretorioAtual = alvo;
    }

    private String resolver(String caminho) {
        if (caminho.startsWith("/")) return normalizar(caminho);
        if (diretorioAtual.equals("/")) return normalizar("/" + caminho);
        return normalizar(diretorioAtual + "/" + caminho);
    }

    private String normalizar(String caminho) {
        String[] partes = caminho.split("/");
        java.util.Deque<String> pilha = new java.util.ArrayDeque<>();
        for (String p : partes) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.equals("..")) { if (!pilha.isEmpty()) pilha.pop(); continue; }
            pilha.push(p);
        }
        if (pilha.isEmpty()) return "/";
        StringBuilder sb = new StringBuilder();
        java.util.Iterator<String> it = pilha.descendingIterator();
        while (it.hasNext()) sb.append('/').append(it.next());
        return sb.toString();
    }

    private String arg(String[] partes, int i, String padrao) {
        return partes.length > i ? partes[i] : padrao;
    }

    private String exigir(String[] partes, int i) throws IOException {
        if (partes.length <= i) throw new IOException("argumento ausente");
        return partes[i];
    }

    private void ajuda() {
        System.out.println("comandos:");
        System.out.println("  ls [caminho]              listar entradas");
        System.out.println("  cd <caminho>              mudar diretório");
        System.out.println("  pwd                       diretório atual");
        System.out.println("  mkdir <caminho>           criar diretório");
        System.out.println("  rmdir <caminho>           apagar diretório vazio");
        System.out.println("  touch <caminho>           criar arquivo vazio");
        System.out.println("  rm <caminho>              apagar arquivo");
        System.out.println("  mv <origem> <destino>     renomear/mover");
        System.out.println("  cp <origem> <destino>     copiar arquivo");
        System.out.println("  write <caminho> <texto>   escrever texto");
        System.out.println("  cat <caminho>             ler texto");
        System.out.println("  info                      mostrar superblock");
        System.out.println("  crash                     simular crash na próxima escrita");
        System.out.println("  sair                      encerrar");
    }
}
