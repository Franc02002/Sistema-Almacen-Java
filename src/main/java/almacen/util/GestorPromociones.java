package almacen.util;

import almacen.modelo.PromocionCategoria;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Registro en memoria sincronizado con la base de datos que resuelve el porcentaje
 * de descuento promocional para una categoría y cantidad dadas.
 * Por defecto mantiene las promociones históricas activas hasta que la configuración
 * de base de datos las sobrescriba o desactive.
 */
public final class GestorPromociones {

    private static volatile boolean promocionesActivasGlobal = true;
    private static volatile List<PromocionCategoria> reglasActivas = crearReglasPorDefecto();

    private GestorPromociones() {
    }

    public static List<PromocionCategoria> crearReglasPorDefecto() {
        List<PromocionCategoria> base = new ArrayList<>();
        base.add(new PromocionCategoria(0, "Higiene", 4, new BigDecimal("8.00"), true));
        base.add(new PromocionCategoria(0, "Galletitas", 3, new BigDecimal("8.00"), true));
        return Collections.unmodifiableList(base);
    }

    public static void restablecerPorDefecto() {
        promocionesActivasGlobal = true;
        reglasActivas = crearReglasPorDefecto();
    }

    public static void actualizarConfiguracion(boolean activasGlobal, List<PromocionCategoria> nuevasReglas) {
        promocionesActivasGlobal = activasGlobal;
        if (nuevasReglas == null) {
            reglasActivas = Collections.emptyList();
        } else {
            reglasActivas = Collections.unmodifiableList(new ArrayList<>(nuevasReglas));
        }
    }

    public static boolean isPromocionesActivasGlobal() {
        return promocionesActivasGlobal;
    }

    public static List<PromocionCategoria> obtenerReglasCargadas() {
        return reglasActivas;
    }

    /**
     * Devuelve el mayor porcentaje de descuento aplicable para la categoría y cantidad
     * indicadas, o {@code 0.00} si no corresponde descuento o las promociones están desactivadas.
     */
    public static BigDecimal obtenerPorcentajeDescuento(String categoria, int cantidad) {
        if (!promocionesActivasGlobal || categoria == null || categoria.trim().isEmpty() || cantidad <= 0) {
            return MonedaUtil.CERO_MONEDA;
        }
        String catNorm = categoria.trim();
        BigDecimal mejorPct = MonedaUtil.CERO_MONEDA;
        List<PromocionCategoria> snapshot = reglasActivas;
        for (int i = 0; i < snapshot.size(); i++) {
            PromocionCategoria regla = snapshot.get(i);
            if (regla != null && regla.isActiva()
                    && regla.getCategoria().equalsIgnoreCase(catNorm)
                    && cantidad >= regla.getCantidadMinima()
                    && regla.getPorcentajeDescuentoDecimal().compareTo(mejorPct) > 0) {
                mejorPct = regla.getPorcentajeDescuentoDecimal();
            }
        }
        return mejorPct;
    }
}
