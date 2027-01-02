package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;

/**
 * Regla promocional configurable por categoría de producto
 * (ejemplo: a partir de N unidades en una categoría, aplicar X% de descuento).
 */
public class PromocionCategoria {

    private int idPromocion;
    private String categoria;
    private int cantidadMinima;
    private BigDecimal porcentajeDescuento;
    private boolean activa;

    public PromocionCategoria() {
        this(0, "", 1, MonedaUtil.CERO_MONEDA, true);
    }

    public PromocionCategoria(int idPromocion, String categoria, int cantidadMinima,
                              BigDecimal porcentajeDescuento, boolean activa) {
        this.idPromocion = idPromocion;
        this.categoria = categoria != null ? categoria.trim() : "";
        this.cantidadMinima = Math.max(1, cantidadMinima);
        this.porcentajeDescuento = MonedaUtil.maximoCeroMoneda(porcentajeDescuento);
        if (this.porcentajeDescuento.compareTo(MonedaUtil.CIEN) > 0) {
            this.porcentajeDescuento = MonedaUtil.CIEN;
        }
        this.activa = activa;
    }

    public int getIdPromocion() {
        return idPromocion;
    }

    public void setIdPromocion(int idPromocion) {
        this.idPromocion = idPromocion;
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria != null ? categoria.trim() : "";
    }

    public int getCantidadMinima() {
        return cantidadMinima;
    }

    public void setCantidadMinima(int cantidadMinima) {
        this.cantidadMinima = Math.max(1, cantidadMinima);
    }

    public BigDecimal getPorcentajeDescuentoDecimal() {
        return porcentajeDescuento;
    }

    public double getPorcentajeDescuento() {
        return porcentajeDescuento.doubleValue();
    }

    public void setPorcentajeDescuentoDecimal(BigDecimal porcentajeDescuento) {
        BigDecimal val = MonedaUtil.maximoCeroMoneda(porcentajeDescuento);
        this.porcentajeDescuento = val.compareTo(MonedaUtil.CIEN) > 0 ? MonedaUtil.CIEN : val;
    }

    public boolean isActiva() {
        return activa;
    }

    public void setActiva(boolean activa) {
        this.activa = activa;
    }
}
