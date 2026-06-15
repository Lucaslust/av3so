# Simulador de Sistema de Arquivos com Journaling

Trabalho da disciplina **T303-26 — Projeto de Sistema Operacional**, Universidade de Fortaleza.

Simulador em Java de um sistema de arquivos persistido em um único arquivo de imagem,
com **Write-Ahead Logging (WAL)** para garantir atomicidade das operações diante de falhas.

**Repositório:** <https://github.com/Lucaslust/av3so>

### Dupla

- Lucas Lustosa Dias
- João Pedro Alexandrino Brasil

---

## Parte 1 — Introdução ao Sistema de Arquivos com Journaling

### O que é um sistema de arquivos

Um sistema de arquivos (FS) é a estrutura de dados que o sistema operacional mantém
sobre um dispositivo de armazenamento para oferecer ao usuário a abstração de
**arquivos nomeados** organizados em **diretórios**. Sem ele, o usuário precisaria
endereçar dados diretamente em blocos de disco — o FS resolve nomeação, organização
hierárquica, controle de espaço livre e metadados (tamanho, tempos de acesso, permissões).

Internamente, um FS divide o disco em **blocos** de tamanho fixo (4 KB neste projeto) e
mantém estruturas de controle: um **superblock** descrevendo o FS, **bitmaps** para
saber o que está livre, **inodes** com os metadados de cada arquivo, e **diretórios**
que mapeiam nomes para números de inode.

### Importância

- Persistência: garantir que dados gravados sobrevivam a reinícios.
- Organização: tornar gerenciável uma coleção que pode chegar a milhões de arquivos.
- Integridade: manter o estado consistente mesmo diante de falhas (queda de energia, crash).

### O problema que o journaling resolve

Uma operação simples como criar um arquivo toca **vários blocos**: o bitmap de inodes,
o bitmap de blocos, o inode novo, e o bloco de dados do diretório pai. Se o sistema
cair entre uma escrita e outra, o FS fica em **estado inconsistente** — por exemplo,
um inode marcado como ocupado sem dono, ou uma entrada de diretório apontando para
inode liberado.

Antes do journaling, a solução era o `fsck`: ao montar após uma queda, varrer **todo o
disco** procurando inconsistências. Em discos grandes isso leva horas. O **journaling**
substitui esse processo por um *replay* de um log pequeno, executado em segundos.

### Tipos de journaling

- **Write-Ahead Logging (WAL)** — *usado neste projeto*. Antes de aplicar a mudança no
  local definitivo, ela é registrada em uma área separada (o journal). Se o sistema
  cair, o journal é consultado no boot e usado para concluir (REDO) ou desfazer (UNDO)
  operações pendentes. É a abordagem clássica em SGBDs e em FS como ext3/ext4.
- **Log-structured** — o FS *inteiro* é um log sequencial; toda escrita vai no fim. Bom
  para discos rotacionais e SSDs, mas exige *garbage collection* contínuo. Exemplos: LFS, F2FS.
- **Copy-on-Write (COW)** — nunca sobrescreve um bloco; escreve em bloco novo e atualiza
  ponteiros atomicamente. Permite snapshots quase de graça. Exemplos: ZFS, Btrfs, APFS.

O custo do WAL é a **escrita dupla**: o dado vai duas vezes ao disco (no journal e no
destino final). Em troca, obtemos **atomicidade** e recovery rápido.

---

## Parte 2 — Arquitetura do Simulador

### Estruturas de dados

O disco é simulado por **um único arquivo binário** (`disco.img`) acessado via
`RandomAccessFile`. O layout é:

```
Bloco 0:        Superblock
Bloco 1:        Bitmap de blocos
Bloco 2:        Bitmap de inodes
Blocos 3..N:    Tabela de inodes
Blocos N+1..M:  Blocos de dados
Blocos M+1..F:  Journal (área reservada)
```

#### Superblock

Bloco 0 da imagem. Guarda metadados globais: *magic number*, tamanho do bloco,
total de blocos, total de inodes, endereços de início de cada região e o número do
inode raiz.

#### Bitmaps

Vetores de bits: bit *i* indica se o bloco (ou inode) *i* está ocupado. Buscar espaço
livre vira O(n/8) bytes — barato. O projeto usa 1 bloco de bitmap (4 KB → 32 768 bits),
limitando o disco a **32 768 blocos = 128 MB**.

#### Inodes

Cada inode ocupa **128 bytes** e contém: tipo (livre/arquivo/diretório), tamanho em
bytes, timestamps de criação e modificação, contagem de blocos usados e **24 ponteiros
diretos** para blocos de dados. Limite por arquivo: 24 × 4 KB = **96 KB**.

#### Diretórios

Um diretório é apenas um arquivo especial cujos blocos de dados contêm uma lista de
entradas `(número-de-inode, nome)`, cada uma com 64 bytes. Cada bloco comporta 64
entradas. Esse desacoplamento entre **nome** (na entrada de diretório) e **identidade**
(o inode) é o que permite renomear sem mover dados.

### Journaling — implementação WAL

A área de journal fica no fim da imagem. Sua estrutura interna:

```
Bloco 0 do journal:   Cabeçalho (magic, próxima posição, próximo txId)
Demais blocos:        Registros sequenciais
```

Tipos de registro (cada um ocupa blocos inteiros para simplificar):

| Tipo          | Tamanho | Conteúdo                                                          |
|---------------|---------|-------------------------------------------------------------------|
| `BEGIN`       | 1 bloco | tipo, txId                                                        |
| `WRITE_BLOCK` | 3 blocos| [tipo, txId, bloco-alvo] · [dado antigo] · [dado novo]            |
| `COMMIT`      | 1 bloco | tipo, txId                                                        |

#### Como uma operação atravessa o WAL

Quando uma operação inicia (ex: `mkdir`), o `Sistema` abre uma transação:

1. `journal.registrarBegin(txId)` — grava `BEGIN` no journal.
2. Instala um **interceptador** em `Disco`. Toda chamada a `escreverBloco` passa a:
   a. Ler o conteúdo antigo do bloco.
   b. Gravar `WRITE_BLOCK(txId, bloco, antigo, novo)` no journal e dar `fsync`.
   c. Só então escrever o bloco no destino real.
3. Ao final, `journal.registrarCommit(txId)` grava o `COMMIT` com `fsync`.
4. O cabeçalho do journal é zerado para a próxima transação.

#### Recovery no `montar`

Antes de qualquer operação, ao montar a imagem:

1. Varrer o journal sequencialmente.
2. Agrupar registros por `txId`.
3. Para cada transação:
   - **Se tem `COMMIT`** → REDO: aplicar `dado novo` aos blocos alvo.
   - **Se não tem `COMMIT`** → UNDO: restaurar `dado antigo` nos blocos alvo.
4. Limpar o journal.

Assim, **toda operação é atômica do ponto de vista do crash**: ou todos os blocos foram
atualizados (COMMIT existia), ou nenhum foi (UNDO restaura tudo).

---

## Parte 3 — Implementação em Java

Pacote raiz: `com.unifor.os`. Organização:

```
src/main/java/com/unifor/os/
├── Main.java                  ← ponto de entrada CLI
├── disco/
│   └── Disco.java             ← RandomAccessFile + interceptador de escritas
├── fs/
│   ├── Superblock.java        ← leitura/escrita do bloco 0
│   ├── Bitmap.java            ← alocação por bits
│   ├── Inode.java             ← leitura/escrita de inodes
│   ├── EntradaDiretorio.java  ← par (inode, nome)
│   ├── Diretorio.java         ← leitura/escrita de entradas
│   ├── Formatador.java        ← cria imagem zerada + superblock
│   ├── Sistema.java           ← monta e expõe API de baixo nível, controla transações
│   ├── Operacoes.java         ← API de alto nível em transações WAL
│   └── FileSystemSimulator.java ← fachada de "chamadas de métodos" (API pública)
├── journal/
│   ├── TipoRegistro.java
│   └── Journal.java           ← grava BEGIN/WRITE/COMMIT + recovery
└── shell/
    └── Shell.java             ← REPL
```

### Principais classes

- **`Disco`** — wrapper sobre `RandomAccessFile`. Expõe `lerBloco`, `escreverBloco`
  (passa pelo interceptador, se houver) e `escreverBlocoDireto` (sem interceptação,
  usado pelo próprio journal e pelo `formatar`). Inclui `CrashSimulado`, lançado quando
  o flag de crash está ativo, para testar a recuperação.

- **`Superblock`** — POJO com os campos do bloco 0; sabe se serializar (`gravar`) e ler
  (`ler`) com validação de *magic number*.

- **`Bitmap`** — carrega 1 bloco de bits e oferece `marcar`, `liberar`, `estaOcupado`,
  `alocar`, `gravar`.

- **`Inode`** — POJO com tipo, tamanho, timestamps e ponteiros. Sabe se serializar dentro
  da tabela de inodes (que vive em vários blocos consecutivos).

- **`Diretorio`** — funções estáticas para `ler`, `buscar`, `adicionar`, `remover` e
  testar `estaVazio`.

- **`Sistema`** — núcleo. Faz `montar(File)`: abre o disco, faz recovery do journal,
  carrega bitmaps, garante existência da raiz. Mantém o estado da **transação atual**
  e expõe `iniciarTransacao` / `commitTransacao` / `abortarTransacao`.

- **`Operacoes`** — API de alto nível. Cada operação é envelopada em
  `iniciarTransacao` → executar → `commitTransacao`. Em caso de exceção, aborta.

- **`FileSystemSimulator`** — fachada pública do simulador. Expõe, com nomes diretos
  (`copiarArquivo`, `apagarArquivo`, `renomearArquivo`, `criarDiretorio`,
  `apagarDiretorio`, `renomearDiretorio`, `listarDiretorio`), o uso por **chamadas
  de métodos** sugerido no enunciado. Internamente apenas delega para `Operacoes`.
  O comando `demo` (ver Parte 4) executa uma sequência dessas chamadas.

- **`Journal`** — escreve registros e implementa `aplicarRecuperacao()`.

- **`Shell`** — REPL com comandos `ls`, `cd`, `pwd`, `mkdir`, `rmdir`, `touch`, `rm`,
  `mv`, `cp`, `write`, `cat`, `info`, `crash`, `sair`.

### Limites de projeto

- Tamanho do bloco: 4 KB
- Máximo de blocos no disco: 32 768 (= 128 MB)
- Máximo de inodes: 32 768
- Tamanho máximo de um arquivo: 24 × 4 KB = 96 KB
- Nome de arquivo/diretório: até 56 bytes UTF-8

---

## Parte 4 — Instalação e funcionamento

### Pré-requisitos

- **Java 21+** (o `pom.xml` está configurado para source/target **21**).
- **Maven 3.6+**

### Compilar

```bash
cd simulador-filesystem
mvn compile
```

> **Alternativa sem o plugin `exec`** — depois de `mvn compile`, é possível rodar
> diretamente com o `java`, substituindo `mvn exec:java -Dexec.args="..."` por:
>
> ```bash
> java -cp target/classes com.unifor.os.Main formatar disco.img 32768
> java -cp target/classes com.unifor.os.Main montar disco.img
> ```

### Formatar uma imagem

Cria o arquivo binário `disco.img` zerado, escreve o superblock e prepara as áreas.

```bash
mvn -q exec:java -Dexec.mainClass=com.unifor.os.Main \
    -Dexec.args="formatar disco.img 32768"
```

`32768` = número de blocos. Cada bloco tem 4 KB → essa é a imagem máxima de **128 MB**.
Você pode usar valores menores para testes (mínimo: 32 blocos).

### Inspecionar o superblock

```bash
mvn -q exec:java -Dexec.mainClass=com.unifor.os.Main \
    -Dexec.args="info disco.img"
```

### Modo "chamadas de métodos" (demo)

Executa uma sequência de operações chamando diretamente a fachada
`FileSystemSimulator` (criar diretório, criar/escrever/ler arquivo, copiar,
renomear, apagar e listar), imprimindo cada passo:

```bash
mvn -q exec:java -Dexec.mainClass=com.unifor.os.Main \
    -Dexec.args="demo disco.img"
```

### Montar e usar o shell

```bash
mvn -q exec:java -Dexec.mainClass=com.unifor.os.Main \
    -Dexec.args="montar disco.img"
```

Você entra no prompt `/ > `. Comandos:

```
ls [caminho]              listar entradas
cd <caminho>              mudar diretório
pwd                       diretório atual
mkdir <caminho>           criar diretório
rmdir <caminho>           apagar diretório vazio
touch <caminho>           criar arquivo vazio
rm <caminho>              apagar arquivo
mv <origem> <destino>     renomear/mover
cp <origem> <destino>     copiar arquivo
write <caminho> <texto>   escrever texto no arquivo
cat <caminho>             mostrar conteúdo
info                      imprimir superblock
crash                     ativa simulação de crash na próxima escrita
sair                      sair do shell
ajuda                     mostra esta lista
```

### Sessão de exemplo

```
/ > mkdir /docs
/ > touch /docs/oi.txt
/ > write /docs/oi.txt ola mundo
/ > cat /docs/oi.txt
ola mundo
/ > cp /docs/oi.txt /docs/copia.txt
/ > ls /docs
  .  (inode 1)
  ..  (inode 1)
  oi.txt  (inode 2)
  copia.txt  (inode 3)
/ > mv /docs/copia.txt /docs/renomeada.txt
/ > rm /docs/oi.txt
/ > ls /docs
  .  (inode 1)
  ..  (inode 1)
  renomeada.txt  (inode 3)
/ > sair
```

### Demonstrando a recuperação por journaling

1. Monte a imagem e faça algumas operações normais.
2. Digite `crash`, depois um comando que faça uma escrita (ex: `mkdir /x`).
3. O processo morre com `[crash] simulação ativada — encerrando sem commit`.
4. Monte novamente: o `Sistema.montar` faz `journal.aplicarRecuperacao()`, que detecta a
   transação sem `COMMIT` e faz **UNDO** dos blocos alterados. A mensagem
   `[journal] recuperação: redo=0 undo=N` é impressa.
5. Confira com `ls /`: o diretório `/x` não existe — como se a operação nunca tivesse
   acontecido.

### Recursos usados

- `java.io.RandomAccessFile` — acesso aleatório à imagem.
- `java.nio.ByteBuffer` — leitura/escrita de campos binários com endianness controlada.
- `FileDescriptor.sync()` — equivalente do `fsync` (garante durabilidade no disco real).
- Pacotes da JDK padrão; nenhuma dependência externa além do JUnit (não usado em runtime).
