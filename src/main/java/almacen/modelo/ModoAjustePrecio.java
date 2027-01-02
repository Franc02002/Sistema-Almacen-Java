package almacen.modelo;

/**
 * Define la modalidad de ajuste de precios aplicable a una selección múltiple de productos:
 * - {@link #MANTENER_MARGEN_NUEVO_COSTO}: actualiza el costo a un monto fijo ($) y escala la venta manteniendo el % de recargo.
 * - {@link #MANTENER_MARGEN_PORCENTAJE_COSTO}: ajusta costo y venta en un porcentaje (%) manteniendo el mismo % de recargo.
 * - {@link #SUMAR_MONTO}: suma un monto fijo (+$) al precio de venta y recalcula el margen.
 * - {@link #RESTAR_MONTO}: resta un monto fijo (-$) al precio de venta y recalcula el margen.
 * - {@link #FIJAR_PRECIO}: fija un precio de venta exacto (=$) y recalcula el margen.
 */
public enum ModoAjustePrecio {
    SUMAR_MONTO,
    RESTAR_MONTO,
    FIJAR_PRECIO,
    MANTENER_MARGEN_NUEVO_COSTO,
    MANTENER_MARGEN_PORCENTAJE_COSTO
}
