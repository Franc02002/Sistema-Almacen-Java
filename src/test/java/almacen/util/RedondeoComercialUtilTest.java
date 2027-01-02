package almacen.util;

import almacen.modelo.ModoRedondeoPrecio;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests unitarios de la estrategia de redondeo escalonado comercial:
 * rangos ($10, $50, $100, $500), los 3 modos y la regla anti-pérdida.
 */
class RedondeoComercialUtilTest {

    @Test
    @DisplayName("Escalones correctos en cada rango de precioBruto")
    void escalonesPorRango() {
        assertEquals(new BigDecimal("10"), RedondeoComercialUtil.obtenerPasoEscalonado(new BigDecimal("499.99")));
        assertEquals(new BigDecimal("50"), RedondeoComercialUtil.obtenerPasoEscalonado(new BigDecimal("500.00")));
        assertEquals(new BigDecimal("50"), RedondeoComercialUtil.obtenerPasoEscalonado(new BigDecimal("1999.99")));
        assertEquals(new BigDecimal("100"), RedondeoComercialUtil.obtenerPasoEscalonado(new BigDecimal("2000.00")));
        assertEquals(new BigDecimal("100"), RedondeoComercialUtil.obtenerPasoEscalonado(new BigDecimal("9999.99")));
        assertEquals(new BigDecimal("500"), RedondeoComercialUtil.obtenerPasoEscalonado(new BigDecimal("10000.00")));
    }

    @Test
    @DisplayName("Modo MAS_CERCANO redondea al múltiplo más cercano en todos los rangos")
    void modoMasCercanoPorRango() {
        // < $500 -> paso $10
        assertEquals(new BigDecimal("320.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("324.40"), new BigDecimal("200.00"), ModoRedondeoPrecio.MAS_CERCANO));
        assertEquals(new BigDecimal("330.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("325.00"), new BigDecimal("200.00"), ModoRedondeoPrecio.MAS_CERCANO));

        // $500 - $1999.99 -> paso $50
        assertEquals(new BigDecimal("1650.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("1674.90"), new BigDecimal("1200.00"), ModoRedondeoPrecio.MAS_CERCANO));
        assertEquals(new BigDecimal("1700.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("1680.00"), new BigDecimal("1200.00"), ModoRedondeoPrecio.MAS_CERCANO));

        // $2000 - $9999.99 -> paso $100
        assertEquals(new BigDecimal("2500.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("2549.00"), new BigDecimal("1800.00"), ModoRedondeoPrecio.MAS_CERCANO));
        assertEquals(new BigDecimal("2600.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("2550.00"), new BigDecimal("1800.00"), ModoRedondeoPrecio.MAS_CERCANO));

        // >= $10000 -> paso $500
        assertEquals(new BigDecimal("12500.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("12740.00"), new BigDecimal("9000.00"), ModoRedondeoPrecio.MAS_CERCANO));
        assertEquals(new BigDecimal("13000.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("12750.00"), new BigDecimal("9000.00"), ModoRedondeoPrecio.MAS_CERCANO));
    }

    @Test
    @DisplayName("Modos HACIA_ARRIBA y SIN_REDONDEO calculan exactamente según especificación")
    void modosHaciaArribaYSinRedondeo() {
        // HACIA_ARRIBA: $1540 -> $1550 (paso $50); $2101 -> $2200 (paso $100); $10001 -> $10500 (paso $500)
        assertEquals(new BigDecimal("1550.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("1540.00"), new BigDecimal("1100.00"), ModoRedondeoPrecio.HACIA_ARRIBA));
        assertEquals(new BigDecimal("2200.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("2101.00"), new BigDecimal("1500.00"), ModoRedondeoPrecio.HACIA_ARRIBA));
        assertEquals(new BigDecimal("10500.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("10001.00"), new BigDecimal("8000.00"), ModoRedondeoPrecio.HACIA_ARRIBA));

        // SIN_REDONDEO: solo elimina decimales (Math.round)
        assertEquals(new BigDecimal("1680.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("1680.40"), new BigDecimal("1200.00"), ModoRedondeoPrecio.SIN_REDONDEO));
        assertEquals(new BigDecimal("1681.00"), RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("1680.50"), new BigDecimal("1200.00"), ModoRedondeoPrecio.SIN_REDONDEO));
    }

    @Test
    @DisplayName("Regla anti-pérdida: el precio final redondeado nunca queda por debajo de ceil(nuevoCosto)")
    void reglaAntiPerdidaProtegeCosto() {
        // Costo $1.012,30 -> ceil = $1.013,00. Precio bruto $1.015,00 en MAS_CERCANO (paso $50) bajaría a $1.000 (< $1.013).
        // La regla anti-pérdida debe elevarlo al piso ceil(nuevoCosto) = $1.013,00.
        BigDecimal resultado = RedondeoComercialUtil.redondearPrecioComercial(
                new BigDecimal("1015.00"), new BigDecimal("1012.30"), ModoRedondeoPrecio.MAS_CERCANO);
        assertEquals(new BigDecimal("1013.00"), resultado);
    }
}
