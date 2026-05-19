package com.unifor.os.fs;

import com.unifor.os.disco.Disco;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class Superblock {

    public static final int MAGIC = 0x5A53464F;
    public static final int BLOCO_SUPERBLOCK = 0;
    public static final int TAMANHO_INODE = 128;
    public static final int INODE_INVALIDO = -1;

    public final int magic;
    public final int tamanhoBloco;
    public final int totalBlocos;
    public final int totalInodes;
    public final int blocoBitmapBlocos;
    public final int blocoBitmapInodes;
    public final int blocoInicioInodes;
    public final int blocoInicioDados;
    public final int blocoInicioJournal;
    public final int totalBlocosJournal;
    public final int inodeRaiz;

    public Superblock(int totalBlocos, int totalInodes, int blocoBitmapBlocos, int blocoBitmapInodes,
                      int blocoInicioInodes, int blocoInicioDados, int blocoInicioJournal,
                      int totalBlocosJournal, int inodeRaiz) {
        this.magic = MAGIC;
        this.tamanhoBloco = Disco.TAMANHO_BLOCO;
        this.totalBlocos = totalBlocos;
        this.totalInodes = totalInodes;
        this.blocoBitmapBlocos = blocoBitmapBlocos;
        this.blocoBitmapInodes = blocoBitmapInodes;
        this.blocoInicioInodes = blocoInicioInodes;
        this.blocoInicioDados = blocoInicioDados;
        this.blocoInicioJournal = blocoInicioJournal;
        this.totalBlocosJournal = totalBlocosJournal;
        this.inodeRaiz = inodeRaiz;
    }

    private Superblock(ByteBuffer bb) {
        this.magic = bb.getInt();
        this.tamanhoBloco = bb.getInt();
        this.totalBlocos = bb.getInt();
        this.totalInodes = bb.getInt();
        this.blocoBitmapBlocos = bb.getInt();
        this.blocoBitmapInodes = bb.getInt();
        this.blocoInicioInodes = bb.getInt();
        this.blocoInicioDados = bb.getInt();
        this.blocoInicioJournal = bb.getInt();
        this.totalBlocosJournal = bb.getInt();
        this.inodeRaiz = bb.getInt();
    }

    public void gravar(Disco disco) throws IOException {
        byte[] bloco = new byte[Disco.TAMANHO_BLOCO];
        ByteBuffer bb = ByteBuffer.wrap(bloco).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(magic);
        bb.putInt(tamanhoBloco);
        bb.putInt(totalBlocos);
        bb.putInt(totalInodes);
        bb.putInt(blocoBitmapBlocos);
        bb.putInt(blocoBitmapInodes);
        bb.putInt(blocoInicioInodes);
        bb.putInt(blocoInicioDados);
        bb.putInt(blocoInicioJournal);
        bb.putInt(totalBlocosJournal);
        bb.putInt(inodeRaiz);
        disco.escreverBloco(BLOCO_SUPERBLOCK, bloco);
    }

    public static Superblock ler(Disco disco) throws IOException {
        byte[] bloco = disco.lerBloco(BLOCO_SUPERBLOCK);
        ByteBuffer bb = ByteBuffer.wrap(bloco).order(ByteOrder.BIG_ENDIAN);
        Superblock sb = new Superblock(bb);
        if (sb.magic != MAGIC) {
            throw new IOException("magic inválido: imagem não é um sistema de arquivos válido");
        }
        if (sb.tamanhoBloco != Disco.TAMANHO_BLOCO) {
            throw new IOException("tamanho de bloco incompatível: " + sb.tamanhoBloco);
        }
        return sb;
    }

    @Override
    public String toString() {
        return "Superblock{" +
                "totalBlocos=" + totalBlocos +
                ", totalInodes=" + totalInodes +
                ", bitmapBlocos=" + blocoBitmapBlocos +
                ", bitmapInodes=" + blocoBitmapInodes +
                ", inicioInodes=" + blocoInicioInodes +
                ", inicioDados=" + blocoInicioDados +
                ", inicioJournal=" + blocoInicioJournal +
                ", blocosJournal=" + totalBlocosJournal +
                ", inodeRaiz=" + inodeRaiz +
                '}';
    }
}
