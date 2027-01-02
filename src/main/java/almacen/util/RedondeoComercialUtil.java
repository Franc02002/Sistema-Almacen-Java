package almacen.util;

import almacen.modelo.ModoRedondeoPrecio;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Utilidad de redondeo escalonado comercial para precios de mostrador en efectivo.
 *
 * Escalones por rango de {@code precioBruto}:
 * - Menor a $500            -> múltiplo de $10
 * - $500 a $1.999,99        -> múltiplo de $50
 * - $2.000 a $9.999,99      -> múltiplo de $100
 * - $10.000 o más           -> múltiplo de $500
 *
 * Garantiza además la regla anti-pérdida: el precio final redondeado nunca puede
 * quedar por debajo de {@code ceil(nuevoCosto)}.
 */
public final class RedondeoComercialUtil {

    private static final BigDecimal LIMITE_500 = new BigDecimal("500.00");
    private static final BigDecimal LIMITE_2000 = new BigDecimal("2000.00");
    private static final BigDecimal LIMITE_10000 = new BigDecimal("10000.00");

    public static final BigDecimal PASO_10 = new BigDecimal("10");
    public static final BigDecimal PASO_50 = new BigDecimal("50");
    public static final BigDecimal PASO_100 = new BigDecimal("100");
    public static final BigDecimal PASO_500 = new BigDecimal("500");

    private RedondeoComercialUtil() {
    }

    /**
     * Devuelve el múltiplo comercial correspondiente al rango del {@code precioBruto}.
     */
    public static BigDecimal obtenerPasoEscalonado(BigDecimal precioBruto) {
        BigDecimal bruto = MonedaUtil.maximoCeroMoneda(precioBruto);
        if (bruto.compareTo(LIMITE_500) < 0) {
            return PASO_10;
        }
        if (bruto.compareTo(LIMITE_2000) < 0) {
            return PASO_50;
        }
        if (bruto.compareTo(LIMITE_10000) < 0) {
            return PASO_100;
        }
        return PASO_500;
    }

    /**
     * Calcula {@code precioBruto = nuevoCosto * (1 + porcentajeGananciaObjetivo / 100)}
     * con precisión decimal exacta ({@link BigDecimal}, 2 decimales).
     */
    public static BigDecimal calcularPrecioBruto(BigDecimal nuevoCosto, BigDecimal porcentajeGananciaObjetivo) {
        BigDecimal costoSeguro = MonedaUtil.maximoCeroMoneda(nuevoCosto);
        if (costoSeguro.compareTo(BigDecimal.ZERO) <= 0) {
            return MonedaUtil.CERO_MONEDA;
        }
        BigDecimal pct = porcentajeGananciaObjetivo != null ? porcentajeGananciaObjetivo : MonedaUtil.CERO_MONEDA;
        BigDecimal factor = BigDecimal.ONE.add(pct.divide(MonedaUtil.CIEN, 8, RoundingMode.HALF_UP));
        return MonedaUtil.maximoCeroMoneda(costoSeguro.multiply(factor));
    }

    /**
     * Aplica el redondeo escalonado según el {@link ModoRedondeoPrecio} elegido
     * y garantiza la regla anti-pérdida ({@code max(precioRedondeado, ceil(nuevoCosto))}).
     */
    public static BigDecimal redondearPrecioComercial(BigDecimal precioBruto,
                                                      BigDecimal nuevoCosto,
                                                      ModoRedondeoPrecio modo) {
        BigDecimal bruto = MonedaUtil.maximoCeroMoneda(precioBruto);
        ModoRedondeoPrecio modoEfectivo = (modo != null) ? modo : ModoRedondeoPrecio.MAS_CERCANO;

        BigDecimal redondeado;
        if (modoEfectivo == ModoRedondeoPrecio.SIN_REDONDEO) {
            redondeado = bruto.setScale(0, RoundingMode.HALF_UP).setScale(MonedaUtil.ESCALA_MONEDA, RoundingMode.HALF_UP);
        } else {
            BigDecimal paso = obtenerPasoEscalonado(bruto);
            RoundingMode estrategia = (modoEfectivo == ModoRedondeoPrecio.HACIA_ARRIBA)
                    ? RoundingMode.CEILING
                    : RoundingMode.HALF_UP;
            BigDecimal bloques = bruto.divide(paso, 0, estrategia);
            redondeado = bloques.multiply(paso).setScale(MonedaUtil.ESCALA_MONEDA, RoundingMode.HALF_UP);
        }

        // Regla anti-pérdida obligatoria: nunca quedar por debajo de Math.ceil(nuevoCosto)
        if (nuevoCosto != null && nuevoCosto.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal pisoCosto = nuevoCosto
                    .setScale(0, RoundingMode.CEILING)
                    .setScale(MonedaUtil.ESCALA_MONEDA, RoundingMode.HALF_UP);
            if (redondeado.compareTo(pisoCosto) < 0) {
                redondeado = pisoCosto;
            }
        }

        return MonedaUtil.maximoCeroMoneda(redondeado);
    }
}
