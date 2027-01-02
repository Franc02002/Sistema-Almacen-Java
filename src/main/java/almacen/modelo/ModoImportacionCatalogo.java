package almacen.modelo;

/**
 * Define cómo debe actuar el importador masivo de planillas (.xlsx / .csv)
 * frente a productos nuevos y productos ya existentes en el catálogo.
 */
public enum ModoImportacionCatalogo {

    SOLO_NUEVOS("Solo crear productos nuevos (omite existentes)"),
    CREAR_Y_SUMAR_STOCK("Crear nuevos y sumar stock a existentes"),
    CREAR_Y_REEMPLAZAR("Crear nuevos y reemplazar stock y precios");

    private final String etiqueta;

    ModoImportacionCatalogo(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
