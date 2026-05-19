package com.unifor.os.journal;

public final class TipoRegistro {
    public static final int VAZIO = 0;
    public static final int BEGIN = 1;
    public static final int WRITE_BLOCK = 2;
    public static final int COMMIT = 3;

    private TipoRegistro() {}
}
