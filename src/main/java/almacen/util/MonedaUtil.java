package almacen.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Utilidad central de precisión decimal financiera y de inventario usando {@link BigDecimal}
 * con {@link RoundingMode#HALF_UP}, evitando errores de punto flotante binario (IEEE-754 double)
 * en cálculos monetarios (2 decimales) y fracciones de peso en kilogramos (4 decimales).
 */
public final class MonedaUtil {

    public static final int ESCALA_MONEDA = 2;
    public static final int ESCALA_PESO_KG = 4;
    public static final BigDecimal CIEN = new BigDecimal("100");
    public static final BigDecimal MIL = new BigDecimal("1000");
    public static final BigDecimal CERO_MONEDA = BigDecimal.ZERO.setScale(ESCALA_MONEDA, RoundingMode.HALF_UP);
    public static final BigDecimal CERO_PESO = BigDecimal.ZERO.setScale(ESCALA_PESO_KG, RoundingMode.HALF_UP);
    public static final BigDecimal TOLERANCIA_PESO = new BigDecimal("0.0001");
    public static final BigDecimal TOLERANCIA_CENTAVO = new BigDecimal("0.01");

    private MonedaUtil() {
    }

    public static BigDecimal redondearMoneda(BigDecimal valor) {
        if (valor == null) {
            return CERO_MONEDA;
        }
        return valor.setScale(ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public static BigDecimal redondearMoneda(double valor) {
        if (Double.isNaN(valor) || Double.isInfinite(valor)) {
            return CERO_MONEDA;
        }
        return BigDecimal.valueOf(valor).setScale(ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public static BigDecimal redondearPeso(BigDecimal valor) {
        if (valor == null) {
            return CERO_PESO;
        }
        return valor.setScale(ESCALA_PESO_KG, RoundingMode.HALF_UP);
    }

    public static BigDecimal redondearPeso(double valor) {
        if (Double.isNaN(valor) || Double.isInfinite(valor)) {
            return CERO_PESO;
        }
        return BigDecimal.valueOf(valor).setScale(ESCALA_PESO_KG, RoundingMode.HALF_UP);
    }

    public static BigDecimal maximoCeroMoneda(BigDecimal valor) {
        BigDecimal red = redondearMoneda(valor);
        return red.compareTo(BigDecimal.ZERO) < 0 ? CERO_MONEDA : red;
    }

    public static BigDecimal maximoCeroPeso(BigDecimal valor) {
        BigDecimal red = redondearPeso(valor);
        return red.compareTo(BigDecimal.ZERO) < 0 ? CERO_PESO : red;
    }

    /**
     * Calcula los kilogramos exactos (4 decimales) a partir de un monto en pesos y un precio por kilo.
     */
    public static BigDecimal calcularKilosDesdeMonto(BigDecimal montoPesos, BigDecimal precioPorKilo) {
        if (montoPesos == null || precioPorKilo == null
                || montoPesos.compareTo(BigDecimal.ZERO) <= 0
                || precioPorKilo.compareTo(BigDecimal.ZERO) <= 0) {
            return CERO_PESO;
        }
        return montoPesos.divide(precioPorKilo, ESCALA_PESO_KG, RoundingMode.HALF_UP);
    }

    /**
     * Calcula el equivalente redondeado al gramo entero más cercano: round((monto / precioKg) * 1000).
     */
    public static int calcularGramosDesdeMonto(BigDecimal montoPesos, BigDecimal precioPorKilo) {
        if (montoPesos == null || precioPorKilo == null
                || montoPesos.compareTo(BigDecimal.ZERO) <= 0
                || precioPorKilo.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        BigDecimal kilosAltaPrecision = montoPesos.divide(precioPorKilo, 8, RoundingMode.HALF_UP);
        return kilosAltaPrecision.multiply(MIL).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    /**
     * Aplica un porcentaje de aumento o disminución sobre un importe monetario redondeando a 2 decimales.
     */
    public static BigDecimal aplicarAjustePorcentual(BigDecimal importeBase, BigDecimal porcentaje, boolean aumentar) {
        BigDecimal base = redondearMoneda(importeBase);
        BigDecimal pct = porcentaje != null ? porcentaje : BigDecimal.ZERO;
        BigDecimal variacion = pct.divide(CIEN, 8, RoundingMode.HALF_UP);
        BigDecimal factor = aumentar ? BigDecimal.ONE.add(variacion) : BigDecimal.ONE.subtract(variacion);
        return base.multiply(factor).setScale(ESCALA_MONEDA, RoundingMode.HALF_UP);
    }
}
