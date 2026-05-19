package com.unifor.os.fs;

import com.unifor.os.disco.Disco;

import java.io.IOException;

public class Bitmap {

    private final Disco disco;
    private final int blocoBitmap;
    private final int totalBits;
    private final byte[] bytes;

    public Bitmap(Disco disco, int blocoBitmap, int totalBits) throws IOException {
        this.disco = disco;
        this.blocoBitmap = blocoBitmap;
        this.totalBits = totalBits;
        this.bytes = disco.lerBloco(blocoBitmap);
    }

    public boolean estaOcupado(int bit) {
        validar(bit);
        int b = bit >>> 3;
        int m = 1 << (bit & 7);
        return (bytes[b] & m) != 0;
    }

    public void marcar(int bit) {
        validar(bit);
        bytes[bit >>> 3] |= (byte) (1 << (bit & 7));
    }

    public void liberar(int bit) {
        validar(bit);
        bytes[bit >>> 3] &= (byte) ~(1 << (bit & 7));
    }

    public int alocar() {
        for (int i = 0; i < totalBits; i++) {
            if (!estaOcupado(i)) {
                marcar(i);
                return i;
            }
        }
        return -1;
    }

    public void gravar() throws IOException {
        disco.escreverBloco(blocoBitmap, bytes);
    }

    public int totalBits() {
        return totalBits;
    }

    private void validar(int bit) {
        if (bit < 0 || bit >= totalBits) {
            throw new IndexOutOfBoundsException("bit fora do bitmap: " + bit);
        }
    }
}
