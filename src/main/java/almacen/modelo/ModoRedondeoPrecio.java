package almacen.modelo;

/**
 * Estrategia de redondeo comercial aplicable al precio de venta calculado
 * automáticamente cuando se actualiza el precio de costo.
 */
public enum ModoRedondeoPrecio {

    MAS_CERCANO("Al más cercano (Recomendado)"),
    HACIA_ARRIBA("Hacia arriba (Protege margen)"),
    SIN_REDONDEO("Sin redondeo (Entero exacto)");

    private final String etiqueta;

    ModoRedondeoPrecio(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public static ModoRedondeoPrecio desdeTexto(String valor) {
        if (valor == null || valor.trim().isEmpty()) {
            return MAS_CERCANO;
        }
        for (ModoRedondeoPrecio m : values()) {
            if (m.name().equalsIgnoreCase(valor.trim())) {
                return m;
            }
        }
        return MAS_CERCANO;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
